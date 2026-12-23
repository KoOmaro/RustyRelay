// RustyRelay landing page

const RELEASES = "https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/";
const DOWNLOADS = {
  windows: {
    href: RELEASES + "RustyRelay-Setup-v0.2.1-win64.exe",
    label: "Download for Windows",
  },
  mac: {
    href: RELEASES + "RustyRelay-macos-arm64.tar.gz",
    label: "Download for macOS",
  },
  linux: {
    href: RELEASES + "RustyRelay-linux-x86_64.tar.gz",
    label: "Download for Linux",
  },
  android: {
    href: RELEASES + "RustyRelay-v0.2.1-android.apk",
    label: "Download for Android",
  },
};

function detectPlatform() {
  const ua = navigator.userAgent;
  if (/android/i.test(ua)) return "android";
  if (/iphone|ipad|ipod/i.test(ua)) return null;
  if (/macintosh|mac os x/i.test(ua)) return "mac";
  if (/linux/i.test(ua) && !/android/i.test(ua)) return "linux";
  if (/windows/i.test(ua)) return "windows";
  return null;
}

const platform = detectPlatform();
if (platform) {
  const pick = DOWNLOADS[platform];
  document.querySelectorAll(".js-download").forEach((link) => {
    link.href = pick.href;
  });
  const heroLabel = document.querySelector(".hero .js-download-label");
  if (heroLabel) heroLabel.textContent = pick.label;
}

const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

// Hero headline: split into words that rise in one by one
const headline = document.querySelector(".hero h1");
if (headline && !reduceMotion) {
  let wordIndex = 0;
  const nodes = Array.from(headline.childNodes);
  nodes.forEach((node) => {
    if (node.nodeType !== Node.TEXT_NODE) return;
    const frag = document.createDocumentFragment();
    node.textContent.split(/(\s+)/).forEach((part) => {
      if (!part.trim()) {
        frag.appendChild(document.createTextNode(part));
        return;
      }
      const outer = document.createElement("span");
      outer.className = "w";
      const inner = document.createElement("span");
      inner.textContent = part;
      inner.style.setProperty("--d", `${240 + wordIndex * 90}ms`);
      outer.appendChild(inner);
      frag.appendChild(outer);
      wordIndex += 1;
    });
    node.replaceWith(frag);
  });
}

// Scroll progress line
const progress = document.createElement("div");
progress.className = "scroll-progress";
progress.setAttribute("aria-hidden", "true");
document.body.appendChild(progress);

// Header, progress and hero window tilt on scroll
const header = document.getElementById("header");
const windowWrap = document.querySelector(".window-wrap");
let ticking = false;

function updateScroll() {
  const y = window.scrollY;
  header.classList.toggle("scrolled", y > 24);

  const max = document.documentElement.scrollHeight - window.innerHeight;
  progress.style.setProperty("--p", `${max > 0 ? Math.min(100, (y / max) * 100) : 0}%`);

  if (windowWrap && !reduceMotion) {
    const p = Math.min(1, Math.max(0, y / 620));
    windowWrap.style.setProperty("--tilt", `${(1 - p) * 7}deg`);
    windowWrap.style.setProperty("--lift", `${p * -18}px`);
    windowWrap.style.setProperty("--zoom", `${0.985 + p * 0.015}`);
  }
  ticking = false;
}

function onScroll() {
  if (ticking) return;
  ticking = true;
  requestAnimationFrame(updateScroll);
}
window.addEventListener("scroll", onScroll, { passive: true });
updateScroll();

// Count up the numbers in the stats row
function countUp(el) {
  const target = Number(el.dataset.count);
  const prefix = el.dataset.prefix || "";
  const textNode = Array.from(el.childNodes).find((n) => n.nodeType === Node.TEXT_NODE);
  if (!textNode || reduceMotion) return;
  const steps = 34;
  let step = 0;
  const tick = () => {
    step += 1;
    const eased = 1 - Math.pow(1 - step / steps, 3);
    textNode.textContent = prefix + Math.round(target * eased);
    if (step < steps) requestAnimationFrame(tick);
    else textNode.textContent = prefix + target;
  };
  requestAnimationFrame(tick);
}

// Scroll reveals, with a small stagger inside each group
const reveals = document.querySelectorAll("[data-reveal]");
if ("IntersectionObserver" in window) {
  const io = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add("in");
          io.unobserve(entry.target);
          const counter = entry.target.querySelector("[data-count]");
          if (counter) countUp(counter);
        }
      });
    },
    { rootMargin: "0px 0px -8% 0px", threshold: 0.08 }
  );
  reveals.forEach((el) => {
    const siblings = Array.from(el.parentElement.children).filter((n) => n.hasAttribute("data-reveal"));
    const index = Math.max(0, siblings.indexOf(el));
    el.style.transitionDelay = `${Math.min(index, 6) * 70}ms`;
    io.observe(el);
  });
} else {
  reveals.forEach((el) => el.classList.add("in"));
}

// Cursor spotlight on cards
if (window.matchMedia("(hover: hover)").matches) {
  document.querySelectorAll(".card").forEach((card) => {
    const moveGlow = (event) => {
      const box = card.getBoundingClientRect();
      card.style.setProperty("--mx", `${event.clientX - box.left}px`);
      card.style.setProperty("--my", `${event.clientY - box.top}px`);
    };
    card.addEventListener("pointermove", moveGlow);
    card.addEventListener("pointerenter", moveGlow);
  });
}

// Animated in-page anchors
if (!reduceMotion) {
  document.querySelectorAll('a[href^="#"]').forEach((link) => {
    link.addEventListener("click", (event) => {
      const id = link.getAttribute("href");
      if (id.length < 2) return;
      const target = document.querySelector(id);
      if (!target) return;
      event.preventDefault();
      target.scrollIntoView({ behavior: "smooth", block: "start" });
    });
  });
}

// GitHub star count in the corner
(() => {
  const out = document.querySelector("[data-gh-stars]");
  if (!out) return;

  const format = (n) => (n >= 1000 ? `${(n / 1000).toFixed(1).replace(/\.0$/, "")}k` : String(n));
  const show = (n) => {
    out.textContent = format(n);
    out.closest(".gh-stars").setAttribute("aria-label", `Star RustyRelay on GitHub — ${n} stars`);
  };

  const key = "rr-stars";
  try {
    const saved = JSON.parse(localStorage.getItem(key) || "null");
    if (saved && Number.isFinite(saved.n)) {
      show(saved.n);
      if (Date.now() - saved.t < 3600000) return;
    }
  } catch (_) {}

  fetch("https://api.github.com/repos/Sujalx77/RustyRelay", { headers: { Accept: "application/vnd.github+json" } })
    .then((res) => (res.ok ? res.json() : null))
    .then((data) => {
      const n = data && data.stargazers_count;
      if (!Number.isFinite(n)) return;
      show(n);
      try {
        localStorage.setItem(key, JSON.stringify({ n, t: Date.now() }));
      } catch (_) {}
    })
    .catch(() => {});
})();

// One open FAQ at a time
const faqItems = document.querySelectorAll(".faq-item");

faqItems.forEach((item) => {
  item.addEventListener("toggle", () => {
    if (!item.open) return;
    faqItems.forEach((other) => {
      if (other !== item) other.open = false;
    });
  });
});
