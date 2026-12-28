package codehax.lang

/**
 * The classes and interfaces of a program, and the checks that need to see them together:
 * what `extends` and `implements` point at, clashes between members, overrides, and whether
 * every interface method is provided. All of it runs before the program does.
 */
internal class ClassTable(
    program: Program,
    private val report: (ErrorCode, Span, Array<out Pair<String, String>>) -> Unit,
) {
    private val classes = program.body.filterIsInstance<ClassDecl>().associateBy { it.name }
    private val interfaces = program.body.filterIsInstance<InterfaceDecl>().associateBy { it.name }
    private val enums = program.body.filterIsInstance<EnumDecl>().associateBy { it.name }

    private fun error(
        code: ErrorCode,
        span: Span,
        vararg details: Pair<String, String>,
    ) = report(code, span, details)

    fun isInterface(name: String) = name in interfaces

    fun find(name: String): ClassDecl? = classes[name]

    fun findEnum(name: String): EnumDecl? = enums[name]

    /** [decl] followed by the classes it extends, stopping at `Error`, an unknown name or a cycle. */
    fun lineage(decl: ClassDecl): List<ClassDecl> {
        val seen = LinkedHashSet<ClassDecl>()
        var current: ClassDecl? = decl
        while (current != null && seen.add(current)) current = current.superclass?.let { classes[it.name] }
        return seen.toList()
    }

    private fun extendsError(decl: ClassDecl) = lineage(decl).last().superclass?.name == ERROR_CLASS

    /** The number of arguments needed to create a [decl], or null when an unknown parent makes it unclear. */
    fun constructorArity(decl: ClassDecl): Int? {
        if (decl.isRecord) return decl.fields.size
        val chain = lineage(decl)
        chain.firstNotNullOfOrNull { it.init }?.let { return it.params.size }
        val top = chain.last().superclass?.name
        return when (top) {
            null -> 0
            ERROR_CLASS -> 1
            else -> null
        }
    }

    /** True when [name] is a field or method of [decl] or an ancestor. */
    fun hasMember(
        decl: ClassDecl,
        name: String,
    ): Boolean =
        lineage(decl).any { c ->
            c.fields.any { it.name == name } || c.methods.any { it.function.name == name }
        }

    fun check() {
        for (decl in classes.values) {
            val parentOk = checkParent(decl)
            checkOwnMembers(decl)
            if (parentOk) checkInherited(decl)
            checkInterfaces(decl)
        }
        for (decl in interfaces.values) {
            decl.methods.groupBy { it.name }.values.filter { it.size > 1 }.forEach {
                error(ErrorCode.E_ALREADY_DECLARED, it[1].span, "name" to it[1].name)
            }
        }
        enums.values.forEach(::checkValues)
    }

    /** `values` is taken: it is the list of them all. */
    private fun checkValues(decl: EnumDecl) {
        val seen = hashSetOf(ENUM_VALUES)
        for (value in decl.values) {
            if (!seen.add(value.name)) error(ErrorCode.E_ALREADY_DECLARED, value.span, "name" to value.name)
        }
    }

    private fun checkParent(decl: ClassDecl): Boolean {
        val parent = decl.superclass ?: return true
        if (parent.name != ERROR_CLASS && classes[parent.name]?.isRecord != false) {
            error(ErrorCode.E_NOT_A_CLASS, parent.span, "name" to parent.name)
            return false
        }
        val chain = lineage(decl)
        val last = chain.last().superclass?.name
        if (last != null && classes[last] in chain) {
            error(ErrorCode.E_INHERITANCE_CYCLE, parent.span, "class" to decl.name)
            return false
        }
        return true
    }

    private fun checkOwnMembers(decl: ClassDecl) {
        val seen = HashSet<String>()
        val members = decl.fields.map { it.name to it.span } + decl.methods.map { it.function.name to it.function.span }
        for ((name, span) in members.sortedBy { it.second.line }) {
            if (!seen.add(name)) error(ErrorCode.E_ALREADY_DECLARED, span, "name" to name)
        }
    }

    /** A subclass may override methods, keeping their parameters, but may not reuse other member names. */
    private fun checkInherited(decl: ClassDecl) {
        val ancestors = lineage(decl).drop(1)

        fun conflict(
            name: String,
            span: Span,
            owner: String,
        ) = error(ErrorCode.E_MEMBER_CONFLICT, span, "name" to name, "class" to owner)

        for (field in decl.fields) {
            val owner =
                ancestors.firstOrNull { c ->
                    c.fields.any { it.name == field.name } || c.methods.any { it.function.name == field.name }
                }
            if (owner != null) {
                conflict(field.name, field.span, owner.name)
            } else if (extendsError(decl) && field.name in ERROR_FIELDS) {
                conflict(field.name, field.span, ERROR_CLASS)
            }
        }
        for (method in decl.methods) checkOverride(decl, method, ancestors)
    }

    private fun checkOverride(
        decl: ClassDecl,
        method: MethodDecl,
        ancestors: List<ClassDecl>,
    ) {
        val name = method.function.name
        val span = method.function.span
        val fieldOwner = ancestors.firstOrNull { c -> c.fields.any { it.name == name } }
        if (fieldOwner != null || (extendsError(decl) && name in ERROR_FIELDS)) {
            error(ErrorCode.E_MEMBER_CONFLICT, span, "name" to name, "class" to (fieldOwner?.name ?: ERROR_CLASS))
            return
        }
        // Private methods of an ancestor are invisible here, so they are not being overridden.
        val (owner, overridden) =
            ancestors.firstNotNullOfOrNull { c ->
                c.methods.firstOrNull { it.function.name == name && !it.isPrivate }?.let { c to it }
            } ?: return
        if (method.isPrivate) {
            error(ErrorCode.E_OVERRIDE_MISMATCH, span, "name" to name, "class" to owner.name, "reason" to "private")
        } else if (method.function.params.size != overridden.function.params.size) {
            error(
                ErrorCode.E_OVERRIDE_MISMATCH,
                span,
                "name" to name,
                "class" to owner.name,
                "expected" to "${overridden.function.params.size}",
            )
        }
    }

    private fun checkInterfaces(decl: ClassDecl) {
        // A parent's interfaces were checked on the parent, and overrides cannot change the parameters.
        for (ref in decl.interfaces) {
            val contract = interfaces[ref.name]
            if (contract == null) {
                error(ErrorCode.E_NOT_AN_INTERFACE, ref.span, "name" to ref.name)
                continue
            }
            for (required in contract.methods) checkProvides(decl, ref, required)
        }
    }

    private fun checkProvides(
        decl: ClassDecl,
        ref: NameRef,
        required: MethodSig,
    ) {
        val method =
            lineage(decl).firstNotNullOfOrNull { c -> c.methods.firstOrNull { it.function.name == required.name } }
        val details = arrayOf("class" to decl.name, "interface" to ref.name, "method" to required.name)
        when {
            method == null -> error(ErrorCode.E_INTERFACE_NOT_IMPLEMENTED, ref.span, *details)
            method.isPrivate ->
                error(ErrorCode.E_INTERFACE_NOT_IMPLEMENTED, ref.span, *details, "reason" to "private")
            method.function.params.size != required.params.size ->
                error(
                    ErrorCode.E_INTERFACE_NOT_IMPLEMENTED,
                    ref.span,
                    *details,
                    "expected" to "${required.params.size}",
                    "reason" to "parameters",
                )
        }
    }

    private companion object {
        val ERROR_FIELDS = setOf("message", "kind")
    }
}
