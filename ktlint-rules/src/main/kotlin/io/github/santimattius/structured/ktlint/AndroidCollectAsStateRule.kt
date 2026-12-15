package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.FUN
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty

internal class AndroidCollectAsStateRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:android-collect-as-state"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != FUN) return
        val owner = node.psi as? KtNamedFunction ?: return
        if (!owner.hasExplicitAndroidOwner()) return
        if (owner.annotationEntries.any { it.matchesWrittenName(it.typeReference?.typeElement.explicitName(), PREVIEW) }) return
        val body = owner.explicitComposableBody() ?: return
        for (statement in body.statements) {
            val expression = when (statement) {
                is KtProperty -> statement.initializer ?: statement.delegateExpression
                else -> statement
            } as? KtDotQualifiedExpression ?: continue
            val collect = expression.selectorExpression as? KtCallExpression ?: continue
            if (collect.matchesImportedSelector(COLLECT_AS_STATE) && owner.hasWrittenFlowParameter(expression)) {
                emit(expression.node.startOffset, "[COMPOSE_001] Use collectAsStateWithLifecycle for Android Flow collection in a composable.")
            }
        }
    }

    private companion object {
        val PREVIEW = setOf("androidx.compose.ui.tooling.preview.Preview")
        val COLLECT_AS_STATE = setOf("androidx.compose.runtime.collectAsState")
    }
}
