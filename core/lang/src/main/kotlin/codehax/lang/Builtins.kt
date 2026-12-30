package codehax.lang

import java.math.BigDecimal
import java.math.RoundingMode

/** What a built-in sees when it is called: its arguments plus typed accessors that raise friendly errors. */
internal class CallContext(
    val ip: Interpreter,
    val fn: String,
    val args: List<Any?>,
    val span: Span,
) {
    fun fail(
        code: ErrorCode,
        vararg details: Pair<String, String>,
    ): Nothing = ip.fail(code, span, *details)

    /** A value of the right type that this function cannot use (empty list, negative number, ...). */
    fun bad(
        reason: String,
        vararg extra: Pair<String, String>,
    ): Nothing = fail(ErrorCode.E_BAD_ARGUMENT, "function" to fn, "reason" to reason, *extra)

    fun wrongType(
        i: Int,
        expected: String,
    ): Nothing =
        fail(
            ErrorCode.E_BAD_ARG_TYPE,
            "function" to fn,
            "position" to "${i + 1}",
            "expected" to expected,
            "got" to Values.typeName(args[i]),
        )

    fun text(i: Int): String = args[i] as? String ?: wrongType(i, "text")

    @Suppress("UNCHECKED_CAST")
    fun list(i: Int): MutableList<Any?> = args[i] as? MutableList<Any?> ?: wrongType(i, "list")

    @Suppress("UNCHECKED_CAST")
    fun map(i: Int): MutableMap<Any, Any?> = args[i] as? MutableMap<Any, Any?> ?: wrongType(i, "map")

    fun number(i: Int): Number = args[i] as? Number ?: wrongType(i, "number")

    fun integer(i: Int): Long =
        Values.asIntegral(args[i]) ?: if (args[i] is Number) {
            fail(ErrorCode.E_EXPECTED_INTEGER, "got" to Values.show(args[i]))
        } else {
            wrongType(i, "number")
        }

    /** A position 0 until [size]. */
    fun position(
        i: Int,
        size: Int,
    ): Int {
        val p = integer(i)
        if (p < 0 || p >= size) fail(ErrorCode.E_INDEX_OUT_OF_RANGE, "index" to "$p", "length" to "$size")
        return p.toInt()
    }

    fun key(i: Int): Any =
        Values.normalizeKey(args[i]) ?: fail(ErrorCode.E_UNHASHABLE_KEY, "type" to Values.typeName(args[i]))

    fun toLong(d: Double): Long {
        if (d.isNaN() || d >= 9.0e18 || d <= -9.0e18) fail(ErrorCode.E_INT_OVERFLOW)
        return d.toLong()
    }
}

/** The functions every Hax program can call. */
internal object Builtins {
    private val table = LinkedHashMap<String, BuiltinFunction>()

    val all: Map<String, BuiltinFunction> get() = table

    /** Every name the language provides: the functions, plus the `Error` class. */
    val names: Set<String> get() = table.keys + ERROR_CLASS

    fun arity(name: String): IntRange? = table[name]?.let { it.minArgs..it.maxArgs }

    private fun def(
        name: String,
        min: Int,
        max: Int = min,
        impl: (CallContext) -> Any?,
    ) {
        table[name] = BuiltinFunction(name, min, max, impl)
    }

    init {
        defineGeneral()
        defineMath()
        defineText()
        defineLists()
        defineFunctional()
        defineMaps()
    }

    private fun defineGeneral() {
        def("expect", 1) { c -> Expectation(c.args[0]) }
        // Lets the other tasks run; with a number, not before that much made-up time has passed.
        def("pause", 0, 1) { c ->
            val ticks = if (c.args.isEmpty()) 0L else Values.asIntegral(c.args[0]) ?: c.wrongType(0, "number")
            if (ticks < 0) c.bad("negative")
            c.ip.pause(ticks, c.span)
            null
        }
        def("print", 0, Int.MAX_VALUE) { c ->
            c.ip.emit(c.args.joinToString(" ") { Values.show(it) }, c.span)
            null
        }
        def("len", 1) { c ->
            when (val v = c.args[0]) {
                is String -> v.length.toLong()
                is List<*> -> v.size.toLong()
                is Map<*, *> -> v.size.toLong()
                else -> c.wrongType(0, "text, list or map")
            }
        }
        def("str", 1) { c ->
            val s = Values.show(c.args[0])
            c.ip.checkText(s.length.toLong(), c.span)
            s
        }
        def("type", 1) { c -> Values.typeName(c.args[0]) }
        def("num", 1) { c -> toNumber(c, 0) }
        def("int", 1) { c ->
            when (val n = toNumber(c, 0)) {
                is Long -> n
                else -> c.toLong((n as Double).let { if (it < 0) Math.ceil(it) else Math.floor(it) })
            }
        }
    }

    private fun toNumber(
        c: CallContext,
        i: Int,
    ): Number =
        when (val v = c.args[i]) {
            is Long, is Double -> v as Number
            is String -> {
                val t = v.trim()
                t.toLongOrNull()
                    ?: t.toDoubleOrNull()?.takeIf { it.isFinite() }
                    ?: c.bad("not_a_number", "value" to v)
            }
            else -> c.wrongType(i, "text or number")
        }

    private fun defineMath() {
        def("abs", 1) { c ->
            when (val n = c.number(0)) {
                is Long -> if (n == Long.MIN_VALUE) c.fail(ErrorCode.E_INT_OVERFLOW) else Math.abs(n)
                else -> Math.abs(n.toDouble())
            }
        }
        def("min", 1, Int.MAX_VALUE) { c -> extreme(c, wantMax = false) }
        def("max", 1, Int.MAX_VALUE) { c -> extreme(c, wantMax = true) }
        def("round", 1, 2) { c ->
            val n = c.number(0)
            if (c.args.size == 1) {
                when (n) {
                    is Long -> n
                    else -> {
                        val d = n.toDouble()
                        c.toLong(if (d < 0) -Math.floor(-d + 0.5) else Math.floor(d + 0.5))
                    }
                }
            } else {
                val digits = c.integer(1)
                if (digits < 0 || digits > 15) c.bad("out_of_range")
                if (n is Long) {
                    n
                } else {
                    BigDecimal.valueOf(n.toDouble()).setScale(digits.toInt(), RoundingMode.HALF_UP).toDouble()
                }
            }
        }
        def("floor", 1) { c ->
            when (val n = c.number(0)) {
                is Long -> n
                else -> c.toLong(Math.floor(n.toDouble()))
            }
        }
        def("ceil", 1) { c ->
            when (val n = c.number(0)) {
                is Long -> n
                else -> c.toLong(Math.ceil(n.toDouble()))
            }
        }
        def("sqrt", 1) { c ->
            val d = c.number(0).toDouble()
            if (d < 0) c.bad("negative")
            Math.sqrt(d)
        }
        def("pow", 2) { c ->
            c.ip.binary(BinaryOp.POW, c.number(0), c.number(1), c.span)
        }
    }

    private fun extreme(
        c: CallContext,
        wantMax: Boolean,
    ): Any {
        val single = c.args.size == 1 && c.args[0] is List<*>
        val items: List<Any?> = if (single) c.list(0) else c.args
        if (items.isEmpty()) c.bad("empty_list")
        var best: Number? = null
        for ((i, v) in items.withIndex()) {
            if (v !is Number) c.wrongType(if (single) 0 else i, "number")
            val current = best
            if (current == null) {
                best = v
            } else {
                val cmp = Values.compareNumbers(v, current)
                if ((wantMax && cmp > 0) || (!wantMax && cmp < 0)) best = v
            }
        }
        return best!!
    }

    private fun defineText() {
        def("upper", 1) { c -> c.text(0).uppercase() }
        def("lower", 1) { c -> c.text(0).lowercase() }
        def("trim", 1) { c -> c.text(0).trim() }
        def("split", 2) { c ->
            val sep = c.text(1)
            if (sep.isEmpty()) c.bad("empty_separator")
            val parts = c.text(0).split(sep)
            c.ip.checkCollection(parts.size.toLong(), c.span)
            ArrayList<Any?>(parts)
        }
        def("join", 2) { c ->
            val items = c.list(0)
            val sep = c.text(1)
            val sb = StringBuilder()
            for ((i, item) in items.withIndex()) {
                if (item !is String) c.wrongType(0, "list of text")
                if (i > 0) sb.append(sep)
                sb.append(item)
                c.ip.checkText(sb.length.toLong(), c.span)
            }
            sb.toString()
        }
        def("contains", 2) { c ->
            when (val v = c.args[0]) {
                is String -> v.contains(c.text(1))
                is List<*> -> v.any { Values.equal(it, c.args[1]) }
                else -> c.wrongType(0, "text or list")
            }
        }
        def("substr", 2, 3) { c ->
            val s = c.text(0)
            val start = c.integer(1)
            if (start < 0 || start > s.length) {
                c.fail(ErrorCode.E_INDEX_OUT_OF_RANGE, "index" to "$start", "length" to "${s.length}")
            }
            val length = if (c.args.size == 3) c.integer(2) else s.length - start
            if (length < 0) c.bad("negative")
            val end = minOf(s.length.toLong(), start + length).toInt()
            s.substring(start.toInt(), end)
        }
        def("replace", 3) { c ->
            val s = c.text(0)
            val old = c.text(1)
            val new = c.text(2)
            if (old.isEmpty()) c.bad("empty_pattern")
            var count = 0L
            var from = s.indexOf(old)
            while (from >= 0) {
                count++
                from = s.indexOf(old, from + old.length)
            }
            c.ip.checkText(s.length + count * (new.length - old.length), c.span)
            s.replace(old, new)
        }
        def("chars", 1) { c ->
            val s = c.text(0)
            c.ip.checkCollection(s.length.toLong(), c.span)
            val out = ArrayList<Any?>(s.length)
            for (ch in s) out.add(ch.toString())
            out
        }
        def("index_of", 2) { c ->
            when (val v = c.args[0]) {
                is String -> v.indexOf(c.text(1)).toLong()
                is List<*> -> v.indexOfFirst { Values.equal(it, c.args[1]) }.toLong()
                else -> c.wrongType(0, "text or list")
            }
        }
    }

    private fun defineLists() {
        def("push", 2) { c ->
            val list = c.list(0)
            c.ip.checkCollection(list.size + 1L, c.span)
            list.add(c.args[1])
            null
        }
        def("pop", 1) { c ->
            val list = c.list(0)
            if (list.isEmpty()) c.bad("empty_list")
            list.removeAt(list.size - 1)
        }
        def("insert", 3) { c ->
            val list = c.list(0)
            val at = c.integer(1)
            if (at < 0 || at > list.size) {
                c.fail(ErrorCode.E_INDEX_OUT_OF_RANGE, "index" to "$at", "length" to "${list.size}")
            }
            c.ip.checkCollection(list.size + 1L, c.span)
            list.add(at.toInt(), c.args[2])
            null
        }
        def("remove_at", 2) { c ->
            val list = c.list(0)
            list.removeAt(c.position(1, list.size))
        }
        def("sort", 1) { c ->
            val items = ArrayList(c.list(0))
            when {
                items.all { it is Number } ->
                    items.sortWith { a, b -> Values.compareNumbers(a as Number, b as Number) }
                items.all { it is String } -> items.sortWith { a, b -> (a as String).compareTo(b as String) }
                else -> c.bad("mixed_types")
            }
            items
        }
        def("reverse", 1) { c ->
            when (val v = c.args[0]) {
                is String -> v.reversed()
                is List<*> -> ArrayList<Any?>(v).also { it.reverse() }
                else -> c.wrongType(0, "list or text")
            }
        }
        def("range", 1, 3) { c -> range(c) }
        def("sum", 1) { c ->
            var total: Any? = 0L
            for (v in c.list(0)) {
                if (v !is Number) c.wrongType(0, "list of numbers")
                total = c.ip.binary(BinaryOp.ADD, total, v, c.span)
            }
            total
        }
        def("copy", 1) { c ->
            when (val v = c.args[0]) {
                is List<*> -> ArrayList<Any?>(v)
                is Map<*, *> -> LinkedHashMap<Any?, Any?>(v)
                else -> c.wrongType(0, "list or map")
            }
        }
    }

    /** range(n) is 0 until n; range(a, b) is a until b; range(a, b, step) steps by `step`. */
    private fun range(c: CallContext): Any {
        val start = if (c.args.size >= 2) c.integer(0) else 0L
        val stop = if (c.args.size >= 2) c.integer(1) else c.integer(0)
        val step = if (c.args.size == 3) c.integer(2) else 1L
        if (step == 0L) c.bad("zero_step")
        val distance =
            try {
                Math.subtractExact(stop, start)
            } catch (e: ArithmeticException) {
                c.fail(ErrorCode.E_MEMORY_LIMIT, "what" to "list")
            }
        if (distance == Long.MIN_VALUE || step == Long.MIN_VALUE) c.fail(ErrorCode.E_MEMORY_LIMIT, "what" to "list")
        val goesTowardStop = distance != 0L && (step > 0) == (distance > 0)
        val count = if (goesTowardStop) (Math.abs(distance) - 1) / Math.abs(step) + 1 else 0L
        c.ip.checkCollection(count, c.span)
        val out = ArrayList<Any?>(count.toInt())
        var v = start
        repeat(count.toInt()) {
            out.add(v)
            v += step
        }
        return out
    }

    private fun callback(
        c: CallContext,
        i: Int,
    ): HaxFunction = c.args[i] as? HaxFunction ?: c.wrongType(i, "function")

    /** Functions that take functions. Callbacks receive just the item; `reduce` also gets the running total. */
    private fun defineFunctional() {
        def("map", 2) { c ->
            val items = c.list(0)
            val f = callback(c, 1)
            val out = ArrayList<Any?>(items.size)
            for (item in ArrayList(items)) out.add(c.ip.callFunction(f, listOf(item), c.span))
            out
        }
        def("filter", 2) { c ->
            val items = c.list(0)
            val f = callback(c, 1)
            val out = ArrayList<Any?>()
            for (item in ArrayList(items)) {
                val keep = c.ip.callFunction(f, listOf(item), c.span)
                if (keep !is Boolean) c.fail(ErrorCode.E_EXPECTED_BOOL, "got" to Values.typeName(keep))
                if (keep) out.add(item)
            }
            out
        }
        def("reduce", 2, 3) { c ->
            val items = c.list(0)
            val f = callback(c, 1)
            if (c.args.size == 2 && items.isEmpty()) c.bad("empty_list")
            var total = if (c.args.size == 3) c.args[2] else items[0]
            for (item in ArrayList(items).drop(if (c.args.size == 3) 0 else 1)) {
                total = c.ip.callFunction(f, listOf(total, item), c.span)
            }
            total
        }
    }

    private fun defineMaps() {
        def("keys", 1) { c -> ArrayList<Any?>(c.map(0).keys) }
        def("values", 1) { c -> ArrayList<Any?>(c.map(0).values) }
        def("has", 2) { c -> c.map(0).containsKey(c.key(1)) }
    }
}
