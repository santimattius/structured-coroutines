package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CALL_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

internal class RunBlockingInsteadOfRunTestRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:run-blocking-instead-of-run-test"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CALL_EXPRESSION) return
        val call = node.psi as? KtCallExpression ?: return
        if (!call.matchesCoroutineCallee("runBlocking")) return
        val owner = generateSequence(call.parent) { it.parent }.firstOrNull {
            it is KtFunction || it is KtLambdaExpression || it is KtClassOrObject
        } as? KtNamedFunction ?: return
        if (owner.name == null || owner.bodyExpression?.textRange?.contains(call.textRange) != true) return
        val annotated = owner.annotationEntries.any { entry ->
            entry.matchesWrittenName(entry.typeReference?.typeElement.explicitName(), TEST_ANNOTATIONS)
        }
        if (annotated) emit(node.startOffset, "[TEST_004] Use runTest instead of runBlocking in tests.")
    }

    private companion object {
        val TEST_ANNOTATIONS = setOf("kotlin.test.Test", "org.junit.Test", "org.junit.jupiter.api.Test")
    }
}
