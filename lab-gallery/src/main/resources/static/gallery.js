(() => {
  const modal = document.getElementById("image-modal");
  if (!modal) return;
  const image = modal.querySelector("img");
  const caption = modal.querySelector(".modal-caption");
  const close = () => {
    if (modal.open) modal.close();
    image.removeAttribute("src");
  };
  document.addEventListener("click", event => {
    const trigger = event.target.closest(".image-preview");
    if (trigger) {
      image.src = trigger.dataset.imageUrl;
      image.alt = trigger.dataset.imageName || "Image preview";
      caption.textContent = trigger.dataset.imageName || "";
      modal.showModal();
    }
  });
  modal.querySelector(".modal-close").addEventListener("click", close);
  modal.addEventListener("click", event => { if (event.target === modal) close(); });
  modal.addEventListener("close", () => image.removeAttribute("src"));
})();
