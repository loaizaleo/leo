package io.github.loaizaleo.lector;

import java.io.File;

/**
 * Los modelos de traducción de Mozilla (los de Firefox), que funcionan dentro del teléfono.
 * Se descargan solo si se aceptan, y se comprueba que su SHA-256 sea exactamente el esperado.
 */
enum Modelo {
    INGLES_ESPANOL("en-es", 25,
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/en-es/retrain_hr_fix_names_CUAEXUHoQum_cFqh-ZAryw/exported/model.enes.intgemm.alphas.bin.gz",
            "3b1c399511c01c84c36fae5c0524df44096288efdc8236e182b5c97d7ad2244c",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/en-es/retrain_hr_fix_names_CUAEXUHoQum_cFqh-ZAryw/exported/lex.50.50.enes.s2t.bin.gz",
            "7d51237c0a07027dcd61643cfbbb0f8c48597d19907ef53d2cae9d6bec2cf25c",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/en-es/retrain_hr_fix_names_CUAEXUHoQum_cFqh-ZAryw/exported/vocab.enes.spm.gz",
            "5ae254fa9b15aa182e70fd2a6186b1333c63a29a48043a9224c6aa4fcac058ad"),
    RUSO_INGLES("ru-en", 25,
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/ru-en/next26_RSpwfHrcSUC_rKTnhOEXzw/exported/model.ruen.intgemm.alphas.bin.gz",
            "aa0efa194b3dbd2da129ba0b8db8ef139126cb0914e57072f62061294746f1e2",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/ru-en/next26_RSpwfHrcSUC_rKTnhOEXzw/exported/lex.50.50.ruen.s2t.bin.gz",
            "c944e753f298bbdf6506388de7257fb48cbd12c83e2807e2c284fc323771895b",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/ru-en/next26_RSpwfHrcSUC_rKTnhOEXzw/exported/vocab.ruen.spm.gz",
            "de8af5f87e231ee4016cec4bb482e6b584cb1ca34dcb624fc7b8398f25bb35df"),
    CHINO_INGLES("zh-en", 38,
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/zh-en/cjk_retrain_base-memory_cNY_yaJCStGwnTeXgW8A5w/exported/model.zhen.intgemm.alphas.bin.gz",
            "5cd149601802fc8a18124a1c1306144dbbedc058630c4ddb2d53aa76fa9c7c06",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/zh-en/cjk_retrain_base-memory_cNY_yaJCStGwnTeXgW8A5w/exported/lex.50.50.zhen.s2t.bin.gz",
            "8524dd4c93ffd7f0ae7be32f77a7c14fea7cdbbebe34ea6ad0ec368d5ddd8b13",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/zh-en/cjk_retrain_base-memory_cNY_yaJCStGwnTeXgW8A5w/exported/vocab.zhen.spm.gz",
            "dff594318ab7d8b7b60b844ab98ebe6b932ae8045fab15235404c787715965b3"),
    ALEMAN_INGLES("de-en", 25,
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/de-en/retrain_hr2_WZOW24i4QJmIib61LeHfwg/exported/model.deen.intgemm.alphas.bin.gz",
            "3e6f7c2c2425d10824797270b382bee718ff34af2cab9308841c82ca46dc6f20",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/de-en/retrain_hr2_WZOW24i4QJmIib61LeHfwg/exported/lex.50.50.deen.s2t.bin.gz",
            "113b98460468360cca68c042e1cddf49c4e1931cbb975ed04349c9a3bd607010",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/de-en/retrain_hr2_WZOW24i4QJmIib61LeHfwg/exported/vocab.deen.spm.gz",
            "69f730becafa48e3bb2c244eab66456877c08959a02f2bd5519b5a3088b62f9c"),
    FRANCES_INGLES("fr-en", 26,
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/fr-en/retrain_hr_EFgIftH_RrCyzl5gjemVNg/exported/model.fren.intgemm.alphas.bin.gz",
            "15f997bc0d13808b0b0fbd0786e684a3c8a52adcd8071844b76123fdacbf2b90",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/fr-en/retrain_hr_EFgIftH_RrCyzl5gjemVNg/exported/lex.50.50.fren.s2t.bin.gz",
            "87c6752ea908f5f0347c10ac0cf7d80d9c2f4f20c81c90168f3e8230b56d4440",
            "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/models/fr-en/retrain_hr_EFgIftH_RrCyzl5gjemVNg/exported/vocab.fren.spm.gz",
            "783abf3abe075afdf8d85d233994bef2c3a064e935ab1bed946820aff6ac002a");

    /** Los nombres con que se guardan, en el orden en que los espera el motor. */
    static final String[] PARTES = {"model", "lex", "vocab"};

    final String par;
    /** Tamaño de la descarga. */
    final int megas;
    final String[] direcciones;
    final String[] huellas;

    Modelo(String par, int megas, String modelo, String huellaModelo,
            String lexico, String huellaLexico, String vocabulario, String huellaVocabulario) {
        this.par = par;
        this.megas = megas;
        this.direcciones = new String[] {modelo, lexico, vocabulario};
        this.huellas = new String[] {huellaModelo, huellaLexico, huellaVocabulario};
    }

    File archivo(File carpeta, int parte) {
        return new File(carpeta, par + "." + PARTES[parte]);
    }

    /** Cada archivo aparece con su nombre final solo después de comprobar su huella. */
    boolean instalado(File carpeta) {
        for (int i = 0; i < PARTES.length; i++) {
            if (!archivo(carpeta, i).exists()) {
                return false;
            }
        }
        return true;
    }
}
