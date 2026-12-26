# El aula

![Ordenadores sobre una bancada de mesas](img/aula.png)

## Mesa Verde de Seminario

Las mesas que están seguidas y **miran hacia el mismo lado** se unen en una bancada y pierden las patas interiores. Se minan más rápido con hacha.

**Receta** (salen 3): `P` es cualquier tablón, `G` tinte verde e `I` lingote de hierro.

```text
P G P
I _ I
I _ I
```

## Ordenador

El bloque es la torre. Haz clic derecho sobre él con un periférico para instalarlo, y con la mano vacía para quitarlo.

Sobre una mesa, la torre se queda encima hasta que instalas el monitor; entonces baja debajo del tablero. Si rompes la mesa, el ordenador cae como objeto junto con sus periféricos.

### Qué significa la pantalla

| Pantalla | Significado |
|---|---|
| Negra | Falta el teclado o el ratón |
| Triángulo amarillo | No hay red |
| Escritorio azul | Conectado a un servidor |

### Recetas

`G` es lingote de oro, `I` lingote de hierro, `R` polvo de redstone, `B` bloque de redstone y `K` alga seca. `_` es un hueco.

| Ordenador | Teclado | Ratón | Monitor |
|---|---|---|---|
| `G I`<br>`B I`<br>`G I` | `I K I`<br>`G R G` | `K I`<br>`R G` | `K K K`<br>`I R I`<br>`_ I _` |

## Servidor

!!! note "Solo en creativo"
    El servidor todavía no tiene receta.

Un ordenador tiene red si se cumple una de estas dos cosas:

- Hay un servidor **justo detrás** de él, al otro lado de la pantalla.
- Está sobre una mesa, y **alguna mesa de su bancada tiene un servidor al lado**.

Así, un solo servidor al final de una bancada conecta todos sus ordenadores. Si una mesa está girada, la bancada se corta ahí.
