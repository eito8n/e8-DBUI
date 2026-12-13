(() => {
  const track = document.getElementById("sim-slides-track");
  const dots = Array.from(document.querySelectorAll(".sim-dot"));
  const leftDrawer = document.getElementById("sim-drawer-left");
  const rightDrawer = document.getElementById("sim-drawer-right");
  const leftBtn = document.getElementById("btn-drawer-left");
  const rightBtn = document.getElementById("btn-drawer-right");
  const miniClock = document.getElementById("sim-mini-clock");
  const bigTime = document.getElementById("sim-big-time");

  let currentSlide = 0;
  const totalSlides = dots.length;
  let autoSlideTimer = null;

  function setSlide(index) {
    currentSlide = ((index % totalSlides) + totalSlides) % totalSlides;
    if (track) {
      track.style.transform = `translateY(-${currentSlide * 100}%)`;
    }
    dots.forEach((dot, i) => {
      dot.classList.toggle("active", i === currentSlide);
    });
  }

  function startAutoFlow() {
    stopAutoFlow();
    autoSlideTimer = window.setInterval(() => {
      const leftOpen = leftDrawer?.classList.contains("open");
      const rightOpen = rightDrawer?.classList.contains("open");
      if (!leftOpen && !rightOpen) {
        setSlide(currentSlide + 1);
      }
    }, 3600);
  }

  function stopAutoFlow() {
    if (autoSlideTimer !== null) {
      window.clearInterval(autoSlideTimer);
      autoSlideTimer = null;
    }
  }

  dots.forEach((dot) => {
    dot.addEventListener("click", () => {
      const idx = Number(dot.getAttribute("data-slide") || "0");
      leftDrawer?.classList.remove("open");
      rightDrawer?.classList.remove("open");
      leftBtn?.classList.remove("active");
      rightBtn?.classList.remove("active");
      setSlide(idx);
      startAutoFlow();
    });
  });

  leftBtn?.addEventListener("click", () => {
    const nextOpen = !leftDrawer?.classList.contains("open");
    leftDrawer?.classList.toggle("open", nextOpen);
    leftBtn.classList.toggle("active", nextOpen);
    if (nextOpen) {
      rightDrawer?.classList.remove("open");
      rightBtn?.classList.remove("active");
    }
  });

  rightBtn?.addEventListener("click", () => {
    const nextOpen = !rightDrawer?.classList.contains("open");
    rightDrawer?.classList.toggle("open", nextOpen);
    rightBtn.classList.toggle("active", nextOpen);
    if (nextOpen) {
      leftDrawer?.classList.remove("open");
      leftBtn?.classList.remove("active");
    }
  });

  const simDate = document.getElementById("sim-date");
  const weekdays = ["日", "月", "火", "水", "木", "金", "土"];

  function updateClock() {
    const now = new Date();
    const hh = String(now.getHours()).padStart(2, "0");
    const mm = String(now.getMinutes()).padStart(2, "0");
    const ss = String(now.getSeconds()).padStart(2, "0");
    if (miniClock) miniClock.textContent = `${hh}:${mm}`;
    if (bigTime) bigTime.innerHTML = `${hh}:${mm}<span class="sim-sec">${ss}</span>`;
    if (simDate) {
      const y = now.getFullYear();
      const m = now.getMonth() + 1;
      const d = now.getDate();
      const w = weekdays[now.getDay()];
      const reiwa = y - 2018;
      const eraLabel = reiwa >= 1 ? `令和${reiwa}年` : "";
      simDate.textContent = `${y}年${m}月${d}日（${w}）${eraLabel ? `・ ${eraLabel}` : ""}`;
    }
  }

  updateClock();
  window.setInterval(updateClock, 1000);
  startAutoFlow();

  // Fetch latest GitHub Release info for eito8n/e8-DBUI (non-blocking)
  fetch("https://api.github.com/repos/eito8n/e8-DBUI/releases/latest", {
    headers: { Accept: "application/vnd.github+json" }
  })
    .then((res) => (res.ok ? res.json() : null))
    .then((release) => {
      if (!release || !release.tag_name) return;
      const tagEl = document.getElementById("latest-release-tag");
      const heroBtn = document.getElementById("hero-download-btn");
      const heroLabel = document.getElementById("hero-download-label");
      if (tagEl) {
        tagEl.textContent = `Latest: ${release.tag_name} (eito8n/e8-DBUI)`;
      }
      const apkAsset = Array.isArray(release.assets)
        ? release.assets.find((a) => typeof a.name === "string" && a.name.endsWith(".apk"))
        : null;
      if (apkAsset && apkAsset.browser_download_url && heroBtn && heroLabel) {
        heroBtn.setAttribute("href", apkAsset.browser_download_url);
        heroLabel.textContent = `APKをダウンロード (${release.tag_name})`;
      } else if (release.html_url && heroBtn && heroLabel) {
        heroBtn.setAttribute("href", release.html_url);
        heroLabel.textContent = `最新リリース (${release.tag_name})`;
      }
    })
    .catch(() => {
      // Keep default Releases page link silently
    });
})();
