package codehax.i18n

internal object Spanish {
    /** Argument values that appear in messages and need translating (type names, token names). */
    val words: Map<String, String> =
        mapOf(
            "number" to "número",
            "text" to "texto",
            "bool" to "booleano",
            "list" to "lista",
            "map" to "mapa",
            "nil" to "nil",
            "function" to "función",
            "task" to "tarea",
            "end of line" to "el fin de la línea",
            "end of file" to "el fin del archivo",
            "list of text" to "una lista de textos",
            "list of numbers" to "una lista de números",
            "text, list or map" to "texto, lista o mapa",
            "text or list" to "texto o lista",
            "list or map" to "lista o mapa",
            "list or text" to "lista o texto",
            "text or number" to "texto o número",
            "then" to "then",
            "end" to "end",
        )

    val templates: Map<String, String> =
        mapOf(
            // Lexer
            "E_UNEXPECTED_CHAR" to "No entiendo el carácter `{char}` aquí.",
            "E_UNTERMINATED_STRING" to "A este texto le falta la comilla de cierre (\").",
            "E_BAD_ESCAPE" to "`\\{char}` no es una secuencia válida. Usa \\n, \\t, \\\" o \\\\.",
            "E_NUMBER_TOO_BIG" to "El número {text} es demasiado grande.",
            // Parser
            "E_UNEXPECTED_TOKEN" to "Esperaba {expected} aquí, pero encontré {found}.",
            "E_EXPECTED_EXPRESSION" to "Esperaba un valor aquí, pero encontré {found}.",
            "E_EXPECTED_NAME" to "Esperaba un nombre aquí, pero encontré {found}.",
            "E_EXPECTED_NAME.reserved" to
                "`{found}` es una palabra reservada, no se puede usar como nombre. Elige otro.",
            "E_MISSING_END" to "El `{keyword}` de la línea {line} necesita un `end`.",
            "E_STRAY_BLOCK_KEYWORD" to "Este `{keyword}` no corresponde a ningún bloque.",
            "E_BAD_ASSIGN_TARGET" to "Solo puedes asignar a una variable, un campo o un elemento de una lista o mapa.",
            "E_ASSIGN_IN_CONDITION" to "Una condición compara con `==`. Un solo `=` asigna un valor.",
            "E_CHAINED_COMPARISON" to "Las comparaciones no se pueden encadenar. Escribe `a < b and b < c`.",
            "E_FUNC_NOT_TOP_LEVEL" to "Las funciones se definen al nivel principal, no dentro de otro bloque.",
            "E_NESTING_TOO_DEEP" to "Este código está anidado a demasiada profundidad para leerlo.",
            "E_TRY_WITHOUT_CATCH" to "Un `try` necesita una parte `catch` o `finally`.",
            // Resolver
            "E_IMPORT_NOT_TOP_LEVEL" to "`import` va en su propia línea, fuera de cualquier bloque.",
            "E_NOT_IN_RECORD" to "Un record solo tiene campos y métodos.",
            "E_NOT_IN_RECORD.init" to "Un record no tiene `init`: sus campos se dan en orden al crearlo.",
            "E_NOT_IN_RECORD.private" to "Todos los campos y métodos de un record son públicos.",
            "E_NOT_IN_RECORD.extends" to "Un record no puede heredar de nada. Sí puede implementar interfaces.",
            "E_NOT_IN_RECORD.default" to "Los campos de un record no tienen valor inicial: cada uno se da al crearlo.",
            "E_ENUM_WITHOUT_VALUES" to "`{name}` necesita al menos un valor entre `enum` y `end`.",
            "E_RECORD_IMMUTABLE" to
                "`{record}` es un record, así que `{name}` no se puede cambiar. Crea un `{record}` nuevo.",
            "E_UNKNOWN_TOOL" to "No hay ninguna herramienta llamada `{name}`. ¿Quisiste decir `{suggestion}`?",
            "E_UNKNOWN_TOOL.plain" to "No hay ninguna herramienta llamada `{name}`. Créala antes en tus herramientas.",
            "E_UNKNOWN_TOOL.module" to "No hay ningún módulo ni herramienta llamado `{name}`.",
            "E_MODULE_NOT_FIRST" to "`module` va en la primera línea de su archivo.",
            "E_PRIVATE_OUTSIDE_MODULE" to
                "Aquí `private` necesita un módulo. Empieza el archivo con `module` y un nombre.",
            "E_PRIVATE_OUTSIDE_MODULE.what" to
                "`private` va antes de `func`, `class`, `record`, `enum`, `interface` o `let`.",
            "E_NOT_IMPORTED" to "`{name}` está en el módulo `{module}`. Añade `import {module}` a este archivo.",
            "E_PRIVATE_NAME" to "`{name}` es privado del módulo `{module}`: solo ese archivo puede usarlo.",
            "E_TASK_NEEDS_CALL" to "`task` va antes de una llamada, como `task load()`.",
            "E_NOT_A_TASK" to "`await` espera una tarea, pero esto es {got}.",
            "E_TASK_DEADLOCK" to "Cada tarea está esperando a otra, así que ninguna puede seguir.",
            "E_TASK_LIMIT" to "Había más de {max} tareas sin terminar. Espera algunas antes de empezar más.",
            "E_TOOL_BANNED" to "La herramienta `{name}` usa `{builtin}`, que este reto no permite.",
            "E_UNDEFINED_VAR" to "No conozco `{name}`. ¿Quisiste decir `{suggestion}`?",
            "E_UNDEFINED_VAR.member" to "`{name}` pertenece al objeto. Escribe `self.{name}`.",
            "E_UNDEFINED_VAR.plain" to "No conozco `{name}`. ¿La creaste antes con `let`?",
            "E_ASSIGN_UNDECLARED.member" to "`{name}` pertenece al objeto. Escribe `self.{name}`.",
            "E_ASSIGN_UNDECLARED" to
                "`{name}` todavía no existe. ¿Quisiste decir `{suggestion}`? (Usa `let` para crear una variable nueva.)",
            "E_ASSIGN_UNDECLARED.plain" to "`{name}` todavía no existe. Usa `let {name} = ...` para crearla.",
            "E_ALREADY_DECLARED" to "`{name}` ya existe aquí. Usa `{name} = ...` para cambiarla.",
            "E_NO_TESTS" to "Escribe al menos un bloque `test`.",
            "E_NAME_RESERVED" to "Las pruebas de este reto usan el nombre `{name}`. Elige otro nombre para el tuyo.",
            "E_BREAK_OUTSIDE_LOOP" to "`break` solo funciona dentro de un bucle.",
            "E_CONTINUE_OUTSIDE_LOOP" to "`continue` solo funciona dentro de un bucle.",
            "E_RETURN_OUTSIDE_FUNCTION" to "`return` solo funciona dentro de una función.",
            "E_BUILTIN_BANNED" to "`{name}` no está permitido en este desafío. ¡Constrúyelo tú!",
            // Runtime
            "E_NOT_CALLABLE" to "Un valor de tipo {type} no se puede llamar como una función.",
            "E_WRONG_ARG_COUNT" to "`{name}` recibe {expected} valor(es) pero recibió {got}.",
            "E_TYPE_MISMATCH" to "No se puede usar `{op}` con {left} y {right}.",
            "E_TYPE_MISMATCH.use_str" to
                "No se puede usar `{op}` con {left} y {right}. Usa `str(...)` para convertir un valor en texto antes.",
            "E_TYPE_MISMATCH.unary" to "No se puede usar `{op}` con un valor de tipo {left}.",
            "E_EXPECTED_BOOL" to
                "Una condición debe ser verdadera o falsa, pero esto es un valor de tipo {got}. " +
                "Compara con `==`, `<`, ... para obtener una.",
            "E_EXPECTED_NUMBER" to "Esperaba un número aquí, pero recibí un valor de tipo {got}.",
            "E_EXPECTED_INTEGER" to "Esperaba un número entero aquí, pero recibí {got}.",
            "E_NOT_ITERABLE" to "Solo puedes recorrer una lista, un texto o un mapa, no un valor de tipo {type}.",
            "E_DIV_ZERO" to "No se puede dividir entre cero.",
            "E_INDEX_OUT_OF_RANGE" to
                "La posición {index} no existe. Esto tiene {length} elemento(s) y las posiciones empiezan en 0.",
            "E_KEY_NOT_FOUND" to "La clave {key} no está en el mapa. Comprueba antes con `has(mapa, clave)`.",
            "E_UNHASHABLE_KEY" to
                "Las claves de un mapa deben ser texto, números o valores de un enum, no un valor de tipo {type}.",
            "E_CANNOT_INDEX" to "Un valor de tipo {type} no se puede indexar con `[...]`.",
            "E_CANNOT_ASSIGN_INDEX" to "Un valor de tipo {type} no se puede modificar por posición.",
            "E_BAD_ARG_TYPE" to
                "`{function}` esperaba {expected} en el argumento {position}, pero recibió un valor de tipo {got}.",
            "E_BAD_ARGUMENT" to "`{function}` no puede usar ese valor.",
            "E_BAD_ARGUMENT.empty_list" to "`{function}` necesita una lista con al menos un elemento.",
            "E_BAD_ARGUMENT.negative" to "`{function}` no puede usar un número negativo aquí.",
            "E_BAD_ARGUMENT.not_a_number" to "`{function}` no puede convertir \"{value}\" en un número.",
            "E_BAD_ARGUMENT.out_of_range" to "`{function}` recibió un número fuera de rango.",
            "E_BAD_ARGUMENT.zero_step" to "El paso de un `{function}` no puede ser 0.",
            "E_BAD_ARGUMENT.empty_separator" to "`{function}` necesita un separador que no esté vacío.",
            "E_BAD_ARGUMENT.empty_pattern" to "`{function}` necesita un texto a buscar que no esté vacío.",
            "E_BAD_ARGUMENT.mixed_types" to "`{function}` ordena números o textos, pero no una mezcla de ambos.",
            "E_INT_OVERFLOW" to "Ese número se volvió demasiado grande.",
            "E_ENTRY_NOT_FOUND" to "Este desafío necesita una función llamada `{name}`.",
            "E_THROW_NOT_ERROR" to
                "Solo puedes lanzar un error, como `throw Error(\"mensaje\")`. Esto es un valor de tipo {got}.",
            "E_UNCAUGHT" to "Tu programa lanzó un error que nadie capturó: {message}",
            "E_NO_SUCH_MEMBER" to "Un valor de tipo {type} no tiene `{name}`.",
            "E_CLASS_NOT_TOP_LEVEL" to "Las clases, records, enums e interfaces se definen al nivel principal.",
            "E_SELF_OUTSIDE_CLASS" to "`self` y `super` solo funcionan dentro de los métodos de una clase.",
            "E_NO_SUPERCLASS" to "Esta clase no hereda de otra, así que no hay `super`.",
            "E_NOT_A_CLASS" to "`{name}` no es una clase, así que no se puede heredar de ella.",
            "E_NOT_AN_INTERFACE" to "`{name}` no es una interfaz, así que no se puede implementar.",
            "E_INHERITANCE_CYCLE" to "`{class}` termina heredando de sí misma.",
            "E_MEMBER_CONFLICT" to "`{class}` ya tiene algo llamado `{name}`. Elige otro nombre.",
            "E_OVERRIDE_MISMATCH" to
                "`{name}` reemplaza un método de `{class}`, así que debe recibir los mismos {expected} valor(es).",
            "E_OVERRIDE_MISMATCH.private" to
                "`{name}` reemplaza un método público de `{class}`, así que no puede ser privado.",
            "E_INTERFACE_NOT_IMPLEMENTED" to
                "`{class}` implementa `{interface}`, pero no tiene el método `{method}`.",
            "E_INTERFACE_NOT_IMPLEMENTED.private" to
                "`{method}` en `{class}` no puede ser privado, porque `{interface}` lo exige.",
            "E_INTERFACE_NOT_IMPLEMENTED.parameters" to
                "`{method}` en `{class}` debe recibir {expected} valor(es), como dice `{interface}`.",
            "E_CANNOT_INSTANTIATE" to "`{name}` es una interfaz. Crea una clase que la implemente.",
            "E_CANNOT_INSTANTIATE.enum" to "`{name}` es un enum. Usa uno de sus valores, como `{name}.{value}`.",
            "E_RETURN_VALUE_IN_INIT" to "`init` prepara el objeto; no puede devolver un valor.",
            "E_UNKNOWN_TYPE" to
                "No conozco el tipo `{name}`. Usa number, text, bool, list, map, function o un tipo de tu programa.",
            "E_TYPE_ARGUMENTS" to "`{name}` lleva {expected} tipo(s) entre `<` y `>`.",
            "E_WRONG_TYPE.variable" to "`{name}` guarda {expected}, pero esto es {got}.",
            "E_WRONG_TYPE.argument" to "El valor {position} de `{name}` debe ser {expected}, pero es {got}.",
            "E_WRONG_TYPE.return" to "`{name}` devuelve {expected}, pero esto es {got}.",
            "E_WRONG_TYPE.key" to "Las claves de este mapa son {expected}, pero esto es {got}.",
            "E_WRONG_TYPE" to "Se esperaba {expected}, pero esto es {got}.",
            "E_SIGNATURE_MISMATCH" to
                "Los tipos de `{name}` en `{class}` no coinciden con los que declara `{other}`.",
            "E_TEST_NOT_TOP_LEVEL" to "Las pruebas se escriben al nivel principal, no dentro de otro bloque.",
            "E_UNKNOWN_MATCHER" to "`expect` no tiene `{name}`. Usa toBe, toBeNear, toContain o toThrow.",
            "E_EXPECT_WITHOUT_MATCHER" to "Este `expect` no comprueba nada. Añade algo como `.toBe(...)`.",
            "E_EXPECT_FAILED" to "No se cumplió una expectativa.",
            "E_EXPECT_FAILED.be" to "Se esperaba {expected}, pero se obtuvo {actual}.",
            "E_EXPECT_FAILED.near" to "Se esperaba un número cercano a {expected}, pero se obtuvo {actual}.",
            "E_EXPECT_FAILED.contain" to "Se esperaba que {actual} contuviera {expected}.",
            "E_EXPECT_FAILED.not_a_container" to "`toContain` necesita texto, lista o mapa, pero recibió {actual}.",
            "E_EXPECT_FAILED.throw" to "Se esperaba un error, pero no se lanzó ninguno.",
            "E_EXPECT_FAILED.not_a_function" to
                "`toThrow` necesita una función, como `expect(fn() -> f(1)).toThrow()`. Recibió {actual}.",
            "E_CANNOT_ASSIGN_MEMBER" to "No puedes cambiar los campos `.` de un valor de tipo {type}.",
            "E_CANNOT_ASSIGN_MEMBER.method" to "`{name}` es un método, así que no se le puede asignar un valor.",
            "E_PRIVATE_MEMBER" to "`{name}` es privado: solo el código de `{class}` puede usarlo.",
            // Sandbox limits
            "E_STEP_LIMIT" to "Tu programa tardó demasiado. ¿Hay un bucle infinito?",
            "E_RECURSION_DEPTH" to
                "Demasiadas llamadas a funciones una dentro de otra. ¿Tu recursión llega a detenerse?",
            "E_MEMORY_LIMIT" to "Tu programa intenta usar demasiada memoria (una {what} creció demasiado).",
            "E_OUTPUT_LIMIT" to "Tu programa imprimió demasiado.",
            "E_TIMEOUT" to "Tu programa tardó demasiado en terminar.",
            "E_INTERNAL" to "Algo falló dentro del juego (no es tu culpa). Detalles: {detail}",
        )
}
