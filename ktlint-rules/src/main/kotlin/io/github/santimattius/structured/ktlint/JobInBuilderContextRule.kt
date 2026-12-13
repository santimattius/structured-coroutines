package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression

internal class JobInBuilderContextRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:job-in-builder-context"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val builder = node.psi as? KtCallExpression ?: return
        if (BUILDERS.none { builder.matchesCoroutineCallee(it) }) return
        val args = builder.valueArguments
        val context = args.firstOrNull { it.getArgumentName()?.asName?.asString() == "context" }
            ?: args.firstOrNull()?.takeUnless { it.isNamed() }
            ?: return
        val contextExpression = context.getArgumentExpression() ?: return
        val job = contextExpression.directCall() ?: return
        val message = when {
            job.matchesCoroutineCallee("Job") -> "[DISPATCH_004] Do not pass Job() directly as a coroutine builder context."
            job.matchesCoroutineCallee("SupervisorJob") ->
                "[EXCEPT_001] Use supervisorScope rather than passing SupervisorJob() to a single builder."
            else -> return
        }
        emit(contextExpression.node.startOffset, message)
    }

    private companion object {
        val BUILDERS = setOf("launch", "async", "withContext")
    }
}
