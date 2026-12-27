# Casos de éxito en ventas

Ideas, criterios y casos para responder una pregunta: **¿cómo saber pronto si un modelo de tenis nuevo va a ser un éxito?**

## Objetivo

Definir un conjunto de **indicadores medibles** que permitan, en las primeras semanas de un modelo en tienda:

1. Detectar los modelos que se venden bien para **reabastecerlos a tiempo**.
2. Detectar los que no rotan para **no volver a pedirlos** o moverlos con promoción.
3. Documentar **casos de éxito** (y de fracaso) para aprender qué tienen en común: marca, línea, color, precio, tallas.

## Datos disponibles

Los indicadores se calculan con los datos que ya generan otros proyectos:

| Dato | Fuente | Estado |
|---|---|---|
| Ventas por fecha, cantidad y modelo | `ventas_log.csv` ([reconocimiento](https://github.com/loaizaleo/reconocimiento), [DBVentas](https://github.com/loaizaleo/DBVentas)) | ✅ Se registra |
| Marca, modelo y colores de cada referencia | `categorias_codigoV2.txt`, `marcas.txt`, tablas `modelos` y `colores_modelo` | ✅ Se registra |
| Precio de venta | Mensajes del grupo *Ventas 55* ([bot_telegram](https://github.com/loaizaleo/bot_telegram), monitor de WhatsApp) | ⚠️ Está en los mensajes, pero no unido al modelo |
| Tallas vendidas | Mensajes de *Ventas 55* y *Entra/sale-bodega 55* | ⚠️ Igual que el precio |
| Devoluciones | Grupo *Devoluciones bodega* | ⚠️ Registradas, pero sin unir al modelo |
| **Fecha de llegada del modelo a tienda** | — | ❌ Falta |
| **Unidades recibidas (stock inicial)** y tallas recibidas | — | ❌ Falta |
| Costo de compra | — | ❌ Falta |

Sin fecha de llegada se usa la **fecha de la primera venta** como aproximación.

## Indicadores propuestos

### 1. Velocidad de venta

**Unidades vendidas por día** desde que el modelo llegó (o desde su primera venta).

```
velocidad = unidades vendidas / días en tienda
```

Es el indicador principal. Conviene medirlo a los **7, 14 y 30 días**.

### 2. Constancia

**Porcentaje de días con al menos una venta.** Distingue un modelo que se vende todos los días de uno que tuvo un solo día bueno.

```
constancia = días con venta / días en tienda
```

### 3. Posición en el catálogo

**Ranking del modelo frente a todos los demás en el mismo periodo.** Por ejemplo: "está en el 10 % de los más vendidos de las últimas dos semanas". Corrige el efecto de temporadas buenas o malas, porque compara contra lo que pasaba en la tienda al mismo tiempo.

### 4. Comparación con su familia

Comparar el modelo con **otros colores de la misma línea** o con modelos parecidos de la misma marca. Por ejemplo, un color nuevo de *adistarcs* frente a los colores anteriores de *adistarcs*. Responde: ¿este color funciona mejor o peor que los que ya conocemos?

### 5. Tiempo hasta la primera venta

**Días desde que llegó hasta que se vendió por primera vez.** Un modelo atractivo se vende rápido. *Requiere la fecha de llegada.*

### 6. Porcentaje vendido del stock (*sell-through*)

```
sell-through = unidades vendidas / unidades recibidas
```

Medido a los 30 días, indica si el pedido fue del tamaño correcto. *Requiere las unidades recibidas.*

### 7. Curva de tallas

**Qué tallas se venden y cuáles se quedan.** Un modelo puede ser exitoso pero perder ventas porque se agotan las tallas centrales. Sirve para decidir **qué tallas pedir** al reabastecer.

### 8. Tasa de devoluciones

```
devoluciones = unidades devueltas / unidades vendidas
```

Un modelo que se vende mucho pero se devuelve también es una señal de problema (horma, calidad o talla).

### 9. Precio y margen

Precio promedio de venta y, si se conoce el costo, el margen. Indica si el modelo se vende solo con descuento. *El margen requiere el costo.*

## Criterio de éxito (propuesta para calibrar)

Un modelo nuevo se considera **exitoso** si en sus primeros 14 días cumple la mayoría de estas condiciones:

| Indicador | Señal de éxito | Señal de alerta |
|---|---|---|
| Velocidad | En el 20 % superior del catálogo | En el 50 % inferior |
| Constancia | Vende en al menos la mitad de los días | Vende en menos de 1 de cada 5 días |
| Comparación con su familia | Igual o mejor que el promedio de su línea | Claramente peor |
| Devoluciones | Menos del 5 % | Más del 10 % |
| Sell-through a 30 días | 60 % o más | Menos del 30 % |

Los umbrales son un punto de partida: hay que ajustarlos con los datos reales de la tienda.

## Cómo documentar un caso

Cada caso va en la carpeta `casos/`, en un archivo con el modelo y la fecha, por ejemplo `casos/2025-12_lvskate_gris.md`:

```markdown
# <Modelo> — <color>

- Marca / línea:
- Fecha de llegada (o primera venta):
- Unidades recibidas:
- Precio de venta:

## Resultados a 7 / 14 / 30 días
| Indicador | 7 días | 14 días | 30 días |
|---|---|---|---|
| Unidades vendidas | | | |
| Velocidad (u/día) | | | |
| Constancia | | | |
| Posición en el catálogo | | | |

## Tallas
Más vendidas: · Sin vender:

## Resultado
Éxito / Regular / Fracaso

## Por qué creemos que funcionó (o no)
Color, precio, temporada, exhibición, publicación en redes, etc.

## Decisión tomada
Reabastecer / No volver a pedir / Promoción
```

## Estructura propuesta del repositorio

```
leo/
├── README.md          # Este documento
├── indicadores.md     # Definiciones detalladas y fórmulas
├── casos/             # Un archivo por caso de éxito o fracaso
└── analisis/          # Scripts o cuadernos que calculan los indicadores
```

## Próximos pasos

1. **Registrar la fecha de llegada y las unidades recibidas** de cada modelo nuevo. Es el dato que más falta y el que habilita los indicadores 5 y 6.
2. **Unir precio y tallas al modelo** en el registro de ventas (hoy están solo en los mensajes de los grupos).
3. Escribir un script en `analisis/` que calcule los indicadores 1 a 4 a partir de `ventas_log.csv`.
4. Documentar los primeros casos y ajustar los umbrales del criterio de éxito.

## Nota sobre privacidad

Este repositorio es **público**. Si se suben cifras reales de ventas, precios, costos o datos de clientes, conviene cambiarlo a privado (*Settings → Danger Zone → Change visibility*).
