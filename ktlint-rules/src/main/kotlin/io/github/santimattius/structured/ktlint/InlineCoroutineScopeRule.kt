package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

internal class InlineCoroutineScopeRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:inline-coroutine-scope"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val expression = node.psi as? KtDotQualifiedExpression ?: return
        val builder = expression.selectorExpression as? KtCallExpression ?: return
        if (!builder.matchesImportedSelector(BUILDERS)) return
        val scope = expression.receiverExpression.directCall() ?: return
        if (scope.matchesCoroutineCallee("CoroutineScope")) {
            emit(node.startOffset, "[SCOPE_003] Launch in an existing structured scope instead of creating an inline CoroutineScope.")
        }
    }

    private companion object {
        val BUILDERS = setOf("kotlinx.coroutines.launch", "kotlinx.coroutines.async")
    }
}
