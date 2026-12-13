package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtQualifiedExpression

internal class RealDelayInTestRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:real-delay-in-test"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val delay = node.psi as? KtCallExpression ?: return
        if (!delay.matchesCoroutineCallee("delay")) return
        val statement = delay.directStatement() ?: return
        val blocking = statement.directTrailingLambdaOwner() ?: return
        if (!blocking.matchesCoroutineCallee("runBlocking") || blocking.valueArgumentList?.arguments.orEmpty().isNotEmpty()) return
        val wrapper = (blocking.parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression == blocking } ?: blocking
        val body = wrapper.parent as? KtBlockExpression
        val test = (body?.parent ?: wrapper.parent) as? KtNamedFunction ?: return
        if (test.bodyExpression != (body ?: wrapper)) return
        if (test.annotationEntries.any { it.matchesWrittenName(it.typeReference?.typeElement.explicitName(), TEST_ANNOTATIONS) }) {
            emit(statement.node.startOffset, "[TEST_001] Use runTest with virtual time instead of a real delay in runBlocking.")
        }
    }

    private companion object {
        val TEST_ANNOTATIONS = setOf("kotlin.test.Test", "org.junit.Test", "org.junit.jupiter.api.Test")
    }
}
