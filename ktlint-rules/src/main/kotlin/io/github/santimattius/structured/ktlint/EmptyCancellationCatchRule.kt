package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.CATCH
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCatchClause

internal class EmptyCancellationCatchRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:empty-cancellation-catch"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != CATCH) return
        val clause = node.psi as? KtCatchClause ?: return
        val body = clause.catchBody as? KtBlockExpression ?: return
        if (body.statements.isNotEmpty()) return
        val type = clause.catchParameter?.typeReference ?: return
        if (type.matchesWrittenName(type.typeElement.explicitName(), CANCELLATION_TYPES)) {
            emit(node.startOffset, "[CANCEL_003] Do not swallow CancellationException; rethrow it to preserve cancellation.")
        }
    }

    private companion object {
        val CANCELLATION_TYPES = setOf(
            "kotlin.coroutines.cancellation.CancellationException",
            "kotlinx.coroutines.CancellationException",
            "java.util.concurrent.CancellationException",
        )
    }
}
