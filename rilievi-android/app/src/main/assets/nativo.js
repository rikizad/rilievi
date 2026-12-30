// Collega l'app alle funzioni del telefono quando gira dentro l'APK.
(function () {
  if (!window.Telefono) return;
  const T = window.Telefono;

  function base64(file) {
    return new Promise((ok, no) => {
      const r = new FileReader();
      r.onload = () => ok(String(r.result).split(',')[1] || '');
      r.onerror = () => no(r.error);
      r.readAsDataURL(file);
    });
  }
  // Il file passa al telefono a pezzi, perché con molte foto è grande.
  async function passa(file) {
    const b = await base64(file), P = 1 << 19; // multiplo di 4
    let e = T.inizia();
    for (let i = 0; !e && i < b.length; i += P) e = T.aggiungi(b.slice(i, i + P));
    if (e) throw new Error(e);
  }

  // Dettatura con il riconoscimento vocale del telefono
  let voce = null;
  window.SpeechRecognition = window.webkitSpeechRecognition = class {
    start() { voce = this; T.detta(); }
    stop() {}
  };
  window.__voce = t => {
    const r = voce; voce = null;
    if (!r) return;
    if (t && r.onresult) r.onresult({ resultIndex: 0, results: [Object.assign([{ transcript: t }], { isFinal: true })] });
    if (r.onend) r.onend();
  };

  // Se il salvataggio non riesce c'è un errore, e il verbale NON risulta esportato.
  window.salvaNativo = async (blob, nome) => {
    await passa(blob);
    const e = T.salva(nome);
    if (e) throw new Error(e);
  };
  // Condivisione: un PDF alla volta, oppure il solo testo
  const unPdf = d => d && d.files && d.files.length === 1 && d.files[0].type === 'application/pdf';
  Object.defineProperty(navigator, 'canShare', { configurable: true, value: d => !!unPdf(d) });
  Object.defineProperty(navigator, 'share', { configurable: true, value: async d => {
    if (!unPdf(d)) return T.condividiTesto(d.text || '');
    await passa(d.files[0]);
    const e = T.condividi(d.files[0].name);
    if (e) throw new Error(e);
  } });
})();
