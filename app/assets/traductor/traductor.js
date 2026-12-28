// Une la app con el motor Bergamot. Corre en un WebView oculto y sin acceso a internet:
// los modelos ya están en el teléfono y Traductor.java se los entrega.
'use strict';

// El motor espera estas funciones de Firefox; aquí se usan las que trae él mismo.
const FUNCIONES_GEMM = {
  int8_prepare_a: 'int8PrepareAFallback',
  int8_prepare_b: 'int8PrepareBFallback',
  int8_prepare_b_from_transposed: 'int8PrepareBFromTransposedFallback',
  int8_prepare_b_from_quantized_transposed: 'int8PrepareBFromQuantizedTransposedFallback',
  int8_prepare_bias: 'int8PrepareBiasFallback',
  int8_multiply_and_add_bias: 'int8MultiplyAndAddBiasFallback',
  int8_select_columns_of_b: 'int8SelectColumnsOfBFallback',
};

const CONFIGURACION = `
beam-size: 1
normalize: 1.0
word-penalty: 0
cpu-threads: 0
gemm-precision: int8shiftAlphaAll
skip-cost: true
alignment: soft
quiet: true
quiet-translation: true
max-length-break: 128
mini-batch-words: 1024
workspace: 128
max-length-factor: 2.0
`;

async function bytes(ruta) {
  const respuesta = await fetch(ruta);
  console.log('TEMP recibido', ruta);
  if (!respuesta.ok) throw new Error(`falta ${ruta}`);
  return respuesta.arrayBuffer();
}

const motor = new Promise((resolver, rechazar) => {
  window.Module = {
    instantiateWasm(info, aceptar) {
      const gemm = {};
      for (const [nombre, propia] of Object.entries(FUNCIONES_GEMM)) {
        gemm[nombre] = (...args) => Module.asm[propia](...args);
      }
      bytes('bergamot-translator-worker.wasm')
        .then((wasm) => WebAssembly.instantiate(wasm, {...info, wasm_gemm: gemm}))
        .then(({instance}) => aceptar(instance))
        .catch(rechazar);
      return {};
    },
    onRuntimeInitialized() {
      console.log('TEMP motor listo', Module.HEAP8.length);
      resolver(new Module.BlockingService({cacheSize: 0}));
    },
  };
  const guion = document.createElement('script');
  guion.src = 'bergamot-translator-worker.js';
  guion.onerror = () => rechazar(new Error('no se pudo abrir el motor'));
  document.head.append(guion);
});

const cargados = new Map();

function memoria(contenido, alineacion) {
  const bloque = new Module.AlignedMemory(contenido.byteLength, alineacion);
  bloque.getByteArrayView().set(new Int8Array(contenido));
  return bloque;
}

async function cargar(par) {
  if (cargados.has(par)) return cargados.get(par);
  // Para ahorrar memoria solo quedan cargados en-es y un idioma más.
  for (const [otro, modelo] of cargados) {
    if (otro !== 'en-es' && par !== 'en-es') {
      modelo.delete();
      cargados.delete(otro);
    }
  }
  const vocabularios = new Module.AlignedMemoryList();
  vocabularios.push_back(memoria(await bytes(`modelos/${par}.vocab`), 64));
  const modelo = new Module.TranslationModel(
    CONFIGURACION,
    memoria(await bytes(`modelos/${par}.model`), 256),
    memoria(await bytes(`modelos/${par}.lex`), 64),
    vocabularios,
    null,
  );
  cargados.set(par, modelo);
  return modelo;
}

// La llama Traductor.java. La respuesta vuelve por Puente.listo o Puente.fallo.
async function traducir(pares, textos) {
  try {
    const servicio = await motor;
    const modelos = [];
    for (const par of pares) modelos.push(await cargar(par));
    console.log('TEMP modelos listos', Module.HEAP8.length);
    const entrada = new Module.VectorString();
    const opciones = new Module.VectorResponseOptions();
    for (const texto of textos) {
      entrada.push_back(texto);
      opciones.push_back({alignment: false, html: false, qualityScores: false});
    }
    const respuestas = modelos.length > 1
      ? servicio.translateViaPivoting(...modelos, entrada, opciones)
      : servicio.translate(...modelos, entrada, opciones);
    console.log('TEMP traducido', Module.HEAP8.length);
    const traducidos = textos.map((_, i) => respuestas.get(i).getTranslatedText());
    respuestas.delete();
    entrada.delete();
    opciones.delete();
    Puente.listo(JSON.stringify(traducidos));
  } catch (error) {
    Puente.fallo(String(error));
  }
}
