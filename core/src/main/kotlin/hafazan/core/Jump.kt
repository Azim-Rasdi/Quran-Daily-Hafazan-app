package hafazan.core

const val PAGE_COUNT = 604

/** A page number typed by the user, or null when it is not a page of the mushaf. */
fun parsePage(input: String): Int? = input.trim().toIntOrNull()?.takeIf { it in 1..PAGE_COUNT }
