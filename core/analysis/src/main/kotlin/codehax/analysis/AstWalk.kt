package codehax.analysis

import codehax.lang.Assign
import codehax.lang.AwaitExpr
import codehax.lang.Binary
import codehax.lang.BoolLit
import codehax.lang.Break
import codehax.lang.Call
import codehax.lang.ClassDecl
import codehax.lang.Continue
import codehax.lang.EnumDecl
import codehax.lang.ExprStmt
import codehax.lang.FloatLit
import codehax.lang.ForIn
import codehax.lang.ForRange
import codehax.lang.FuncDecl
import codehax.lang.Ident
import codehax.lang.If
import codehax.lang.Import
import codehax.lang.Index
import codehax.lang.IntLit
import codehax.lang.InterfaceDecl
import codehax.lang.Lambda
import codehax.lang.Let
import codehax.lang.ListLit
import codehax.lang.MapLit
import codehax.lang.Member
import codehax.lang.NilLit
import codehax.lang.Node
import codehax.lang.Program
import codehax.lang.Repeat
import codehax.lang.Return
import codehax.lang.SelfRef
import codehax.lang.StrLit
import codehax.lang.SuperRef
import codehax.lang.TaskExpr
import codehax.lang.TestBlock
import codehax.lang.Throw
import codehax.lang.Try
import codehax.lang.Unary
import codehax.lang.While

/** Every statement and expression of the program, each before the ones inside it, in source order. */
internal fun Program.nodes(): Sequence<Node> = body.asSequence().flatMap { it.walk() }

internal fun Node.walk(): Sequence<Node> =
    sequence {
        yield(this@walk)
        children().forEach { yieldAll(it.walk()) }
    }

/** Exhaustive on purpose: a new kind of node does not compile until the rules can see into it. */
private fun Node.children(): List<Node> =
    when (this) {
        is IntLit, is FloatLit, is StrLit, is BoolLit, is NilLit, is Ident, is SelfRef, is SuperRef -> emptyList()
        is Break, is Continue, is InterfaceDecl, is EnumDecl, is Import -> emptyList()
        is Binary -> listOf(left, right)
        is Unary -> listOf(operand)
        is Call -> listOf(callee) + args
        is Index -> listOf(target, index)
        is ListLit -> items
        is MapLit -> entries.flatMap { listOf(it.first, it.second) }
        is Lambda -> body
        is Member -> listOf(target)
        is TaskExpr -> listOf(call)
        is AwaitExpr -> listOf(task)
        is Let -> listOf(value)
        is Assign -> listOf(target, value)
        is If -> branches.flatMap { listOf(it.condition) + it.body } + elseBody.orEmpty()
        is While -> listOf(condition) + body
        is ForIn -> listOf(iterable) + body
        is ForRange -> listOfNotNull(from, to, step) + body
        is Repeat -> listOf(count) + body
        is Return -> listOfNotNull(value)
        is FuncDecl -> body
        is ExprStmt -> listOf(expr)
        is Throw -> listOf(value)
        is Try -> body + catchBody.orEmpty() + finallyBody.orEmpty()
        is ClassDecl -> fields.mapNotNull { it.default } + listOfNotNull(init) + methods.map { it.function }
        is TestBlock -> body
    }
