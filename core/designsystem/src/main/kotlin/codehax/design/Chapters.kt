package codehax.design

private val CHAPTER_NAMES =
    mapOf(
        "output" to R.string.chapter_output,
        "variables" to R.string.chapter_variables,
        "conditionals" to R.string.chapter_conditionals,
        "loops" to R.string.chapter_loops,
        "strings" to R.string.chapter_strings,
        "lists" to R.string.chapter_lists,
        "functions" to R.string.chapter_functions,
        "grids" to R.string.chapter_grids,
        "maps" to R.string.chapter_maps,
        "recursion" to R.string.chapter_recursion,
        "errors" to R.string.chapter_errors,
        "functional" to R.string.chapter_functional,
        "classes" to R.string.chapter_classes,
        "encapsulation" to R.string.chapter_encapsulation,
        "inheritance" to R.string.chapter_inheritance,
        "interfaces" to R.string.chapter_interfaces,
        "composition" to R.string.chapter_composition,
        "optionals" to R.string.chapter_optionals,
        "clean_code" to R.string.chapter_clean_code,
        "single_responsibility" to R.string.chapter_single_responsibility,
        "open_closed" to R.string.chapter_open_closed,
        "testing" to R.string.chapter_testing,
        "liskov" to R.string.chapter_liskov,
        "refactoring" to R.string.chapter_refactoring,
        "interface_segregation" to R.string.chapter_interface_segregation,
        "dependency_inversion" to R.string.chapter_dependency_inversion,
        "boss" to R.string.chapter_boss,
        "series" to R.string.track_series,
        "binary" to R.string.track_binary,
        "ciphers" to R.string.track_ciphers,
        "sorting" to R.string.track_sorting,
        "searching" to R.string.track_searching,
        "networks" to R.string.track_networks,
        "puzzles" to R.string.track_puzzles,
        "linked" to R.string.track_linked,
        "trees" to R.string.track_trees,
    )

/** The string resource naming a chapter, or null if it has none yet. */
fun chapterNameResource(chapter: String): Int? = CHAPTER_NAMES[chapter]
