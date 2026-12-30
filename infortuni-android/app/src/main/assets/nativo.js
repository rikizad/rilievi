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

  document.addEventListener('DOMContentLoaded', () => {
    const con = async (v, azione) => {
      const f = await fileDi(v);
      await passa(f);
      const e = azione(f.name);
      if (e) throw new Error(e);
    };
    // Se il salvataggio non riesce c'è un errore, e il rapporto NON risulta esportato.
    window.salvaFile = async f => {
      await passa(f);
      const e = T.salva(f.name);
      if (e) throw new Error('ESPORTAZIONE NON RIUSCITA: ' + e);
    };
    window.condividi = v => con(v, n => T.condividi(n)).catch(x => toast('Condivisione non riuscita: ' + x.message));
    window.stampaPdf = v => { toast('Preparo la stampa…'); return con(v, n => T.stampa(n)).catch(x => toast('Stampa non riuscita: ' + x.message)); };
  });
})();
