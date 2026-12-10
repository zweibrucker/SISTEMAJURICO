// Icones (SVG) usados nas paginas. Uso: `${ICONE.mais}Novo`.
const svg = (miolo) => `<svg class="ico" viewBox="0 0 24 24">${miolo}</svg>`;

export const ICONE = {
  mais: svg('<path d="M12 5v14M5 12h14"/>'),
  busca: svg('<circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/>'),
  seta: svg('<path d="M9 6l6 6-6 6"/>'),
  voltar: svg('<path d="M15 6l-6 6 6 6"/>'),
  pessoa: svg('<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7"/>'),
  editar: svg('<path d="M4 20h4L19 9l-4-4L4 16v4z"/>'),
  lixo: svg('<path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/>'),
  x: svg('<path d="M6 6l12 12M18 6L6 18"/>'),
  check: svg('<path d="M5 12.5l4.5 4.5L19 7.5"/>'),
  nuvem: svg('<path d="M12 16V8M8.5 11.5L12 8l3.5 3.5"/><path d="M7 18a4.5 4.5 0 01-.6-8.96A6 6 0 0118 9.5a4 4 0 01-1 7.9"/>'),
  abrir: svg('<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 01-1 1H5a1 1 0 01-1-1V7a1 1 0 011-1h5"/>'),
  baixar: svg('<path d="M12 4v11M7.5 10.5L12 15l4.5-4.5M5 20h14"/>'),
  doc: svg('<path d="M6 3h8l4 4v14H6z"/><path d="M14 3v4h4M9 12h6M9 16h6"/>'),
  chaves: svg('<path d="M8 4c-2 0-3 1-3 3v3l-2 2 2 2v3c0 2 1 3 3 3M16 4c2 0 3 1 3 3v3l2 2-2 2v3c0 2-1 3-3 3"/>'),
  opcoes: svg('<circle cx="5" cy="12" r="1.4"/><circle cx="12" cy="12" r="1.4"/><circle cx="19" cy="12" r="1.4"/>'),
  chat: svg('<path d="M5 18l-1 3 4-2h9a3 3 0 003-3V7a3 3 0 00-3-3H7a3 3 0 00-3 3v9"/>'),
  clipe: svg('<path d="M20 11.5l-8.3 8.3a5 5 0 01-7.1-7.1l8.6-8.6a3.4 3.4 0 014.8 4.8l-8.6 8.6a1.7 1.7 0 01-2.4-2.4l7.9-7.9"/>'),
  enviar: svg('<path d="M4 12l16-8-6 16-2.5-6.5L4 12z"/>'),
};
