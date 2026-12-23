use std::net::SocketAddr;
use std::sync::Arc;
use std::sync::atomic::AtomicBool;
use std::time::Duration;

use clap::{Parser, Subcommand, ValueEnum};
use rustyrelay_core::{
    AudioDirection, ReceiverOptions, SenderOptions, StopToken, discover_peers, list_devices,
    run_receiver_session, run_sender_session,
};
use rustyrelay_proto::{DEFAULT_AUDIO_PORT, DEFAULT_CONTROL_PORT, LatencyPreset};

#[derive(Debug, Parser)]
#[command(
    name = "rustyrelay",
    version,
    about = "Clean-room, low-latency audio streaming utility written in Rust",
    after_help = "Author: Sujalx7 — https://github.com/Sujalx77"
)]
struct Cli {
    #[command(subcommand)]
    command: Commands,
}

#[derive(Debug, Clone, Copy, ValueEnum)]
enum LatencyArg {
    UltraLow,
    Balanced,
    Stable,
}

impl From<LatencyArg> for LatencyPreset {
    fn from(value: LatencyArg) -> Self {
        match value {
            LatencyArg::UltraLow => LatencyPreset::UltraLow,
            LatencyArg::Balanced => LatencyPreset::Balanced,
            LatencyArg::Stable => LatencyPreset::Stable,
        }
    }
}

#[derive(Debug, Subcommand)]
enum Commands {
    /// List available audio output (loopback) and input (microphone) devices.
    Devices,
    /// Capture PC audio (or microphone) and stream it over UDP.
    Send {
        /// Substring of the device name to capture (defaults to system default).
        #[arg(long)]
        device: Option<String>,
        /// Capture from an input device (microphone) instead of system output loopback.
        #[arg(long, default_value_t = false)]
        mic: bool,
        /// Direct UDP destination IP:PORT (skips TCP control pairing handshake).
        #[arg(long)]
        to: Option<SocketAddr>,
        /// Local IP to bind control/UDP sockets.
        #[arg(long, default_value = "0.0.0.0")]
        bind: String,
        /// Advertised audio UDP port.
        #[arg(long, default_value_t = DEFAULT_AUDIO_PORT)]
        port: u16,
        /// Control TCP port for pairing when `--to` is omitted.
        #[arg(long, default_value_t = DEFAULT_CONTROL_PORT)]
        control_port: u16,
        /// Optional pairing PIN required from receivers.
        #[arg(long)]
        pin: Option<String>,
        /// Friendly device name announced during pairing.
        #[arg(long)]
        name: Option<String>,
        /// Also serve a browser WebAudio test receiver on this HTTP/WS port.
        #[arg(long)]
        web_port: Option<u16>,
        /// Disable mDNS LAN advertisement.
        #[arg(long, default_value_t = false)]
        no_mdns: bool,
    },
    /// Stream PC audio straight to any phone or PC browser on your Wi-Fi.
    ServeWeb {
        /// Substring of the device name to capture (defaults to system default).
        #[arg(long)]
        device: Option<String>,
        /// Capture from an input device (microphone) instead of system output loopback.
        #[arg(long, default_value_t = false)]
        mic: bool,
        /// Local IP to bind the HTTP/WebSocket bridge.
        #[arg(long, default_value = "0.0.0.0")]
        bind: String,
        /// HTTP/WebSocket port for the browser receiver page.
        #[arg(long, default_value_t = 8080)]
        port: u16,
    },
    /// Receive a RustyRelay UDP audio stream and play it locally.
    Receive {
        /// Substring of the output device name (defaults to system default).
        #[arg(long)]
        device: Option<String>,
        /// Local IP to bind the UDP receiver socket.
        #[arg(long, default_value = "0.0.0.0")]
        bind: String,
        /// Local UDP port to listen on.
        #[arg(long, default_value_t = DEFAULT_AUDIO_PORT)]
        port: u16,
        /// Sender control TCP address (IP:PORT) to pair with.
        #[arg(long)]
        connect: Option<SocketAddr>,
        /// Pairing PIN if required by the sender.
        #[arg(long)]
        pin: Option<String>,
        /// Friendly device name announced during pairing.
        #[arg(long)]
        name: Option<String>,
        /// Jitter buffer latency preset.
        #[arg(long, value_enum, default_value_t = LatencyArg::Balanced)]
        latency: LatencyArg,
    },
    /// Run a fixed-input benchmark of the audio codec and crypto paths.
    Bench {
        /// Number of audio frames to process.
        #[arg(long, default_value_t = 20_000)]
        frames: usize,
    },
    /// Discover RustyRelay devices on the local network via mDNS.
    Discover {
        /// How many seconds to listen for mDNS advertisements.
        #[arg(long, default_value_t = 3)]
        timeout: u64,
    },
}

fn default_host_name() -> String {
    std::env::var("COMPUTERNAME")
        .or_else(|_| std::env::var("HOSTNAME"))
        .unwrap_or_else(|_| "RustyRelay-PC".to_owned())
}

fn main() {
    let cli = Cli::parse();
    let result = match cli.command {
        Commands::Devices => cmd_devices(),
        Commands::Send {
            device,
            mic,
            to,
            bind,
            port,
            control_port,
            pin,
            name,
            web_port,
            no_mdns,
        } => cmd_send(
            device,
            mic,
            to,
            bind,
            port,
            control_port,
            pin,
            name,
            web_port,
            !no_mdns,
            false,
        ),
        Commands::ServeWeb {
            device,
            mic,
            bind,
            port,
        } => cmd_send(
            device,
            mic,
            None,
            bind,
            DEFAULT_AUDIO_PORT,
            DEFAULT_CONTROL_PORT,
            None,
            None,
            Some(port),
            false,
            true,
        ),
        Commands::Receive {
            device,
            bind,
            port,
            connect,
            pin,
            name,
            latency,
        } => cmd_receive(device, bind, port, connect, pin, name, latency.into()),
        Commands::Bench { frames } => cmd_bench(frames),
        Commands::Discover { timeout } => cmd_discover(timeout),
    };

    if let Err(err) = result {
        eprintln!("error: {err}");
        std::process::exit(1);
    }
}

fn cmd_devices() -> Result<(), Box<dyn std::error::Error>> {
    let devices = list_devices()?;
    if devices.is_empty() {
        println!("No audio devices found.");
        return Ok(());
    }

    println!("Outputs (supports WASAPI loopback capture on Windows):");
    for dev in devices
        .iter()
        .filter(|d| d.direction == AudioDirection::Output)
    {
        let marker = if dev.is_default { "*" } else { " " };
        let loop_tag = if dev.supports_loopback {
            " [loopback]"
        } else {
            ""
        };
        println!(
            "  {marker} [{:>2}] {} ({} Hz, {} ch){loop_tag}",
            dev.index, dev.name, dev.default_sample_rate, dev.channels
        );
    }

    println!("\nInputs (microphones / line-in):");
    for dev in devices
        .iter()
        .filter(|d| d.direction == AudioDirection::Input)
    {
        let marker = if dev.is_default { "*" } else { " " };
        println!(
            "  {marker} [{:>2}] {} ({} Hz, {} ch)",
            dev.index, dev.name, dev.default_sample_rate, dev.channels
        );
    }
    Ok(())
}

fn cmd_discover(timeout_secs: u64) -> Result<(), Box<dyn std::error::Error>> {
    println!("[rustyrelay] scanning local network for _rustyrelay._udp.local. ({timeout_secs}s)...");
    let peers = discover_peers(Duration::from_secs(timeout_secs.max(1)))?;
    if peers.is_empty() {
        println!("No RustyRelay peers discovered.");
        println!("Fallback: connect directly with `rustyrelay receive --connect <IP:59101>`.");
        return Ok(());
    }
    for peer in peers {
        let pin_tag = if peer.pin_required { " [PIN]" } else { "" };
        println!(
            "  • {} ({:?})  {}:{} (ctrl {}){pin_tag}",
            peer.name, peer.role, peer.ip, peer.audio_port, peer.control_port
        );
    }
    Ok(())
}

#[allow(clippy::too_many_arguments)]
fn cmd_send(
    device: Option<String>,
    use_microphone: bool,
    target: Option<SocketAddr>,
    bind_ip: String,
    audio_port: u16,
    control_port: u16,
    pin: Option<String>,
    name: Option<String>,
    web_port: Option<u16>,
    advertise_mdns: bool,
    web_only: bool,
) -> Result<(), Box<dyn std::error::Error>> {
    let opts = SenderOptions {
        device,
        use_microphone,
        target,
        bind_ip: bind_ip.clone(),
        audio_port,
        control_port,
        pin,
        device_name: name.unwrap_or_else(default_host_name),
        muted: Arc::new(AtomicBool::new(false)),
        stats_interval: Duration::from_secs(1),
        web_port,
        advertise_mdns,
        web_only,
        quality: rustyrelay_core::AudioQuality::Studio,
    };

    if web_only {
        println!("[rustyrelay] browser bridge mode active (Ctrl+C to stop)");
    } else {
        match target {
            Some(addr) => println!("[rustyrelay] sending audio directly to {addr} (Ctrl+C to stop)"),
            None => println!(
                "[rustyrelay] waiting for receiver on TCP {bind_ip}:{control_port} (Ctrl+C to stop)"
            ),
        }
    }

    run_sender_session(opts, StopToken::new(), |stats| {
        println!(
            "sent={} pkts  bytes={}  peak={:.1} dB  rms={:.1} dB  elapsed={:.1}s",
            stats.packets_sent,
            stats.bytes_transferred,
            stats.peak_db,
            stats.rms_db,
            stats.elapsed_secs
        );
    })?;
    Ok(())
}

fn cmd_receive(
    device: Option<String>,
    bind_ip: String,
    audio_port: u16,
    connect_control: Option<SocketAddr>,
    pin: Option<String>,
    name: Option<String>,
    latency: LatencyPreset,
) -> Result<(), Box<dyn std::error::Error>> {
    let opts = ReceiverOptions {
        device,
        bind_ip: bind_ip.clone(),
        audio_port,
        connect_control,
        pin,
        device_name: name.unwrap_or_else(default_host_name),
        latency,
        stats_interval: Duration::from_secs(1),
    };

    println!(
        "[rustyrelay] listening on UDP {bind_ip}:{audio_port} (latency: {}, Ctrl+C to stop)",
        latency.label()
    );

    run_receiver_session(opts, StopToken::new(), |stats| {
        println!(
            "recv={} pkts  lost={} ({:.2}%)  late={}  underruns={}  peak={:.1} dB  elapsed={:.1}s",
            stats.packets_received,
            stats.packets_lost,
            stats.loss_percent,
            stats.late_dropped,
            stats.underruns,
            stats.peak_db,
            stats.elapsed_secs
        );
    })?;
    Ok(())
}
const BENCH_SAMPLE_RATE: u32 = 48_000;
const BENCH_CHANNELS: u16 = 2;
const BENCH_FRAME_SAMPLES: usize = 320;

fn bench_frame(phase: usize) -> Vec<f32> {
    let total = BENCH_FRAME_SAMPLES * usize::from(BENCH_CHANNELS);
    (0..total)
        .map(|i| {
            let n = (phase + i) as f32;
            let angle = n * 0.017_453_293;
            angle.sin() * 0.5 + angle.cos() * 0.2
        })
        .collect()
}

fn cmd_bench(frames: usize) -> Result<(), Box<dyn std::error::Error>> {
    use rustyrelay_core::{AudioCodec, Pcm16Codec, SessionCipher};

    if frames == 0 {
        return Err("frames must be greater than 0".into());
    }

    let mut codec = Pcm16Codec::new(BENCH_SAMPLE_RATE, BENCH_CHANNELS, BENCH_FRAME_SAMPLES)?;
    let cipher = SessionCipher::from_passphrase("482910")?;
    let pcm = bench_frame(0);
    let samples_per_frame = pcm.len();
    let mut wire = Vec::with_capacity(samples_per_frame * 2);
    let mut decoded = Vec::with_capacity(samples_per_frame);
    let mut checksum = 0u64;
    let per_frame = |d: std::time::Duration| d.as_secs_f64() * 1_000_000.0 / frames as f64;

    println!(
        "[rustyrelay] bench: {frames} frames of {BENCH_FRAME_SAMPLES} samples x {BENCH_CHANNELS} ch (encode, encrypt, decrypt, decode)"
    );

    let start = std::time::Instant::now();
    for _ in 0..frames {
        codec.encode(&pcm, &mut wire)?;
        checksum = checksum.wrapping_add(wire.len() as u64);
    }
    let encode = start.elapsed();

    let mut sealed = Vec::new();
    let start = std::time::Instant::now();
    for _ in 0..frames {
        sealed = cipher.encrypt(0, 1, &wire)?;
        checksum = checksum.wrapping_add(sealed.len() as u64);
    }
    let encrypt = start.elapsed();

    let start = std::time::Instant::now();
    for _ in 0..frames {
        let opened = cipher.decrypt(0, 1, &sealed)?;
        checksum = checksum.wrapping_add(opened.len() as u64);
    }
    let decrypt = start.elapsed();

    let start = std::time::Instant::now();
    for _ in 0..frames {
        codec.decode(&sealed, &mut decoded)?;
        checksum = checksum.wrapping_add(decoded.len() as u64);
    }
    let decode = start.elapsed();

    let start = std::time::Instant::now();
    for _ in 0..frames {
        codec.encode(&pcm, &mut wire)?;
        let packet = cipher.encrypt(0, 1, &wire)?;
        let opened = cipher.decrypt(0, 1, &packet)?;
        codec.decode(&opened, &mut decoded)?;
        checksum = checksum.wrapping_add(decoded[0].to_bits() as u64);
    }
    let combined = start.elapsed();

    println!("[rustyrelay] bench: stage timings (microseconds per frame)");
    println!("[rustyrelay] bench:   encode  {:>8.3} us", per_frame(encode));
    println!("[rustyrelay] bench:   encrypt {:>8.3} us", per_frame(encrypt));
    println!("[rustyrelay] bench:   decrypt {:>8.3} us", per_frame(decrypt));
    println!("[rustyrelay] bench:   decode  {:>8.3} us", per_frame(decode));
    println!(
        "[rustyrelay] bench: total={:.3}s  per_frame={:.3}us  checksum={checksum:016x}",
        combined.as_secs_f64(),
        per_frame(combined)
    );
    Ok(())
}
