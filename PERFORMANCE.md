# Registro de rendimiento

Qué se cambió para que GitIA sea más rápido o más liviano, y cuánto cambió, medido con `--bench` (ver
[DEVELOPMENT.md](DEVELOPMENT.md#memory)).

## Cómo se mide

Linux, con los flags de JVM del launcher (`Installer.jvmFlags`), 3 grupos de 3 repositorios reales (de 300 a 3.000
commits, de 170 a 3.700 archivos). Cada cambio se compara contra el build inmediatamente anterior, alternando los dos
builds para repartir el ruido:

- **rápido**: `--bench-quick=5`, 45 aperturas de repositorio por corrida, 2 corridas por build. El número es la mediana
  del tiempo de apertura (desde que se abre la pestaña hasta que se ven los primeros commits del log).
- **completo**: `--bench --bench-limit=3`, 2 corridas por build: latencia de apertura, commit y diff (mediana de las
  medianas de cada grupo), FPS del scroll, RSS pico y final, segundos de CPU.

Una corrida sola varía mucho (el mismo build dio 262 y 325 ms para un grupo), así que solo se informan las diferencias
que se mantienen entre corridas.

## 1. El log ya no espera a `git status`

**Problema.** Para armar el log primero se leía el status del working tree, solo para saber si hay cambios sin
commitear (en ese caso la branch actual ocupa el primer carril, debajo de la fila "Cambios sin commitear"). El status
recorre todos los archivos del working tree: hasta 200 ms en un repositorio de 3.700 archivos, mientras que el grafo de
2.000 commits tarda menos de 30 ms. El panel de cambios leía el mismo status al mismo tiempo, así que cada refresco lo
leía dos veces.

**Cambio.** El log usa el último status leído (`RepositoryDataRepository.hasUncommittedChanges`) y recuerda cuál usó (`GraphCommits.hasUncommittedChanges`). Cuando un status más nuevo cambia la respuesta, `RefreshDataUseCase` vuelve a
armar el log. También se probó leer en paralelo las branches, tags, remotes y stashes, y no dio nada medible (entre
todos tardan de 0 a 27 ms), así que se descartó.

|                                                     |              antes |            después |
|-----------------------------------------------------|-------------------:|-------------------:|
| apertura, rápido (mediana de 2 × 45)                |             182 ms |         **143 ms** |
| apertura, completo (mediana de 6 medianas de grupo) |             160 ms |         **109 ms** |
| commit / diff                                       |           2 / 3 ms |           2 / 4 ms |
| FPS, RSS pico, CPU                                  | 23,7, 812 MB, 72 s | 24,0, 810 MB, 73 s |

## 2. Un solo chequeo de actualizaciones para toda la app

**Problema.** `UpdatesRepository.hasUpdatesFlow` era un flow frío, y dos view models de cada pestaña lo convertían en
un `StateFlow`, así que cada pestaña corría su propio loop: un pedido HTTPS (con handshake TLS incluido, que aparecía en
el perfil de CPU de JFR) por pestaña y view model cada 5 minutos, más uno cada vez que se abría una pestaña. Con 20
pestañas abiertas eran ~40 pedidos cada 5 minutos. Además, un pedido fallido (sin conexión) tiraba una excepción dentro
del view model de la pestaña.

**Cambio.** El flow se comparte una sola vez para toda la app (`stateIn(..., SharingStarted.Lazily, null)`) y un error
de red se registra en el log en vez de tirarse.

|                                                              |  antes | después |
|--------------------------------------------------------------|-------:|--------:|
| chequeos de actualización, corrida rápida (45 aperturas)     |     91 |   **1** |
| chequeos de actualización, corrida completa (9 repositorios) |     19 |   **1** |
| apertura, rápido (mediana de 2 × 45)                         | 144 ms |  139 ms |
| CPU, corrida rápida                                          | 30,4 s |  29,4 s |

## 3. El watcher de archivos reusa el status de la pestaña

**Problema.** Al abrir una pestaña, `ObserveRepositoryToRefreshUseCase` leía su propio `git status` completo, solo para
saber qué carpetas están ignoradas y no hay que vigilar. Era un tercer recorrido de todo el working tree en cada
apertura, además del del panel de cambios.

**Cambio.** Espera el status que la pestaña lee al abrirse (`RepositoryDataRepository.status`), que ya trae los
archivos ignorados. Las carpetas nuevas que aparecen después se siguen chequeando con un status limitado a ellas.

El tiempo de apertura no cambia (ese recorrido corría en otro hilo), el CPU sí:

|                                      |  antes |    después |
|--------------------------------------|-------:|-----------:|
| CPU, corrida rápida (45 aperturas)   | 28,7 s | **27,6 s** |
| CPU, corrida completa                | 69,1 s |     68,5 s |
| apertura, rápido (mediana de 2 × 45) | 144 ms |     142 ms |

## 4. Guardar un archivo ya no vuelve a armar el log

**Problema.** Cualquier cambio en el working tree (guardar un archivo en el editor) refrescaba el status, el estado del
repositorio y todo el log: branches, tags, remotes, stashes y el grafo de 2.000 commits, aunque no hubiera cambiado
ningún commit ni ref. El log solo dependía de eso para saber si hay cambios sin commitear.

**Cambio.** Los cambios en el working tree refrescan el status y el estado del repositorio; desde el cambio 1, el log se
vuelve a armar solo cuando el status nuevo cambia si hay cambios sin commitear o no. Los cambios dentro de `.git`
(commits, refs, el index) siguen refrescando todo.

Medido editando 30 veces un archivo trackeado de un repositorio de 3.700 archivos, cada 1,6 s, con la pestaña abierta (CPU del proceso durante las ediciones, 2 corridas cada uno):

|                     |         antes |           después |
|---------------------|--------------:|------------------:|
| CPU en 30 ediciones | 5,51 / 5,59 s | **4,56 / 4,59 s** |
| CPU por edición     |       ~185 ms |       **~153 ms** |

## 5. El diff de un commit no se recarga cuando cambia el working tree

**Problema.** El diff abierto se recargaba en cada refresco del status (`RepositoryOpenViewModel.diffRefreshTrigger`),
mostrara lo que mostrara. El diff de un commit nunca cambia, pero se volvía a formatear (incluida la lectura de los
submódulos) en objetos nuevos, el panel del diff se recomponía y, con el renderer por software, se repintaba toda la
ventana: en un perfil de CPU de async-profiler de las ediciones de abajo, el 55 % del CPU era Skia rellenando la
ventana (`rect_memset32`, `blit_row_color32`), contra un 29 % del status en sí.

**Cambio.** El refresco del status solo recarga el diff de los cambios sin commitear.

Mismo escenario que el cambio 4 (30 ediciones de un archivo trackeado, con el diff de un commit abierto, como lo deja el
benchmark):

|                     |         antes |           después |
|---------------------|--------------:|------------------:|
| CPU en 30 ediciones | 4,55 / 4,56 s | **1,60 / 1,61 s** |
| CPU por edición     |       ~152 ms |        **~53 ms** |

## 6. Menos fondos de ventana completa pintados en cada frame

**Problema.** En Linux la ventana la dibuja el renderer por software de Skia, que repinta toda la ventana en cada
frame, así que cada fondo es un relleno de memoria de toda su superficie (la ventana del benchmark mide 5504 × 2166, 12
millones de píxeles). Un perfil de CPU del benchmark con async-profiler mostró el 58 % del hilo de UI dibujando el
frame, y tres cuartos de eso en `rect_memset32`, rellenando rectángulos. La zona del log se rellenaba cinco veces con el
mismo color: el clear de la ventana, el `Box` raíz de la app, la columna de `AppTabs`, la columna del log y cada fila de
commit (cuyo fondo además tapaba las líneas del grafo que se salen de su columna).

**Cambio.** El `Box` raíz y la columna de `AppTabs` ya no pintan fondo (la barra de pestañas pinta el suyo, de 48 px de
alto), y las filas de commit tampoco: en cambio, el grafo se recorta a su columna. Verificado con `--bench-shots`: las
capturas de los dos builds son idénticas, salvo el antialiasing del borde recortado del grafo (un recorte en vez de un
rectángulo opaco pintado encima) y el hover del puntero real del mouse.

|                                                                |          antes |        después |
|----------------------------------------------------------------|---------------:|---------------:|
| FPS del scroll (promedio de 18 pestañas, 2 corridas completas) |           24,1 |       **29,6** |
| CPU, corrida completa                                          |         68,8 s |         64,8 s |
| apertura / commit / diff                                       | 156 / 2 / 3 ms | 127 / 2 / 2 ms |

## 7. Un index reescrito solo refresca el status

**Problema.** Cualquier cambio dentro de `.git` refrescaba todo: branches, tags, remotes, stashes, submódulos y el log.
El más frecuente no toca commits ni refs: otras herramientas reescriben `.git/index` todo el tiempo (un `git status` en
una terminal actualiza los datos de stat de los archivos, y los IDE lo hacen para mantener su propia vista al día).

**Cambio.** Cuando los únicos cambios en `.git` son `index` o `index.lock`, el watcher refresca el status y el estado
del repositorio, igual que con los cambios en el working tree. Cualquier otra cosa en `.git` (refs, `HEAD`,
`MERGE_HEAD`...) sigue refrescando todo.

Medido tocando un archivo trackeado y corriendo `git status` en una terminal 30 veces, cada 1,6 s, con la pestaña
abierta:

|                        |         antes |           después |
|------------------------|--------------:|------------------:|
| CPU en 30 `git status` | 2,61 / 2,60 s | **1,54 / 1,53 s** |
| CPU por `git status`   |        ~87 ms |        **~51 ms** |

## 8. La pestaña ya no pinta un fondo que AppTab tapa

**Problema.** Al volver a perfilar después de la sección 6: el `TabContent` de cada pestaña abierta rellenaba toda la
pestaña con el color de fondo, y `AppTab`, adentro, volvía a rellenar la misma superficie con el color surface, así que
el primer relleno nunca se veía.

**Cambio.** `TabContent` no pinta fondo. Verificado con `--bench-shots`: la ventana es idéntica, salvo la barra de
pestañas, que agarró una cantidad distinta de pestañas ya abiertas al momento de la captura.

Lo que queda no se puede sacar desde la app: skiko limpia toda la ventana dos veces por frame (una en la picture que
graba, con el fondo del componente AWT, al que `ComposeWindow.background` no llega, y otra en la surface). Poner el
color del primer clear en surface haría innecesario también el relleno de `AppTab`, pero requiere buscar el `SkiaLayer`
de skiko dentro del árbol AWT, así que se dejó afuera.

|                                                                |          antes |       después |
|----------------------------------------------------------------|---------------:|--------------:|
| FPS del scroll (promedio de 27 pestañas, 3 corridas completas) |           29,5 |      **31,9** |
| CPU, corrida completa                                          |         65,7 s |        63,6 s |
| apertura / commit / diff                                       | 106 / 2 / 2 ms | 93 / 2 / 2 ms |

## 9. Linux dibuja con la GPU

**Problema.** El instalador arrancaba la app en Linux con el renderer por software de Skia
(`-Dskiko.renderApi=SOFTWARE_FAST`), para no cargar Mesa y LLVM. Con eso la CPU pinta cada frame píxel por píxel, y con
el escalado fraccional de GNOME sobre Xwayland una ventana maximizada son 12 millones de píxeles: el scroll no pasaba de
26–45 FPS.

**Cambio.** El launcher ya no fuerza el renderer, así que Skia usa OpenGL. La memoria final es la misma: crecen las
librerías compartidas de Mesa (+65 MB de RSS de archivo) y baja la memoria propia (−60 MB), y el pico baja porque ya no
hay buffers de software del tamaño de la ventana. El scroll queda fijo en ~63 FPS en todas las pestañas, con 16 ms
parejos por frame, aunque el monitor del benchmark va a 100 Hz: algo (probablemente el vsync de skiko sobre Xwayland)
limita los frames, no la CPU.

|                                                     | software (3 corridas) | OpenGL (1 corrida) |
|-----------------------------------------------------|----------------------:|-------------------:|
| FPS del scroll (promedio de las pestañas)           |                  31,4 |           **63,2** |
| frame p95                                           |              23–66 ms |          **16 ms** |
| CPU, corrida completa                               |                62,7 s |         **34,0 s** |
| apertura de un repositorio (mediana)                |                112 ms |          **50 ms** |
| RSS pico / final                                    |     818–834 / ~470 MB |   **705** / 472 MB |

## Descartado

- **Status incremental** (leer solo las rutas que cambiaron y mezclarlas con el status anterior, como hace Fork):
  después de la sección 5 el status es el 0,1 % del CPU de una corrida completa del benchmark, y la mezcla tendría que
  contemplar eventos perdidos mientras corre una operación, renames partidos en varios eventos, ediciones de
  `.gitignore`, submódulos y refrescos simultáneos.
- **Leer el log en paralelo**: las lecturas tardan 0–27 ms; ninguna diferencia medible.
- **detekt** (análisis estático de Kotlin, como alternativa a PMD), con sus reglas de rendimiento: 3 `SpreadOperator`
  en caminos que se ejecutan poco y 1 `ExplicitGarbageCollectionCall` en el benchmark; nada que valga la pena cambiar.
