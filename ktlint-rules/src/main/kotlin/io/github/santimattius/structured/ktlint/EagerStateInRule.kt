package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.DOT_QUALIFIED_EXPRESSION
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal class EagerStateInRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:eager-state-in"),
    about = About(
        maintainer = "Structured Coroutines",
        repositoryUrl = "https://github.com/santimattius/structured-coroutines",
        issueTrackerUrl = "https://github.com/santimattius/structured-coroutines/issues",
    ),
) {
    override fun beforeVisitChildNodes(node: ASTNode) {
        if (node.elementType != DOT_QUALIFIED_EXPRESSION) return
        val expression = node.psi as? KtDotQualifiedExpression ?: return
        val stateIn = expression.selectorExpression as? KtCallExpression ?: return
        if (!stateIn.matchesImportedSelector(STATE_IN)) return
        if (expression.receiverExpression.directCall()?.matchesWrittenCallee(FLOW_BUILDERS) != true) return
        val scope = stateIn.argument("scope", 0) as? KtNameReferenceExpression ?: return
        if (!scope.matchesWrittenName(scope.getReferencedName(), LIFECYCLE_SCOPES)) return
        val started = stateIn.argument("started", 1) as? KtDotQualifiedExpression ?: return
        if ((started.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() != "Eagerly") return
        val sharingStarted = started.receiverExpression
        if (sharingStarted.matchesWrittenName(sharingStarted.writtenQualifier(), SHARING_STARTED)) {
            emit(started.node.startOffset, "[FLOW_006] Prefer SharingStarted.WhileSubscribed for stateIn on a lifecycle scope.")
        }
    }

    private fun KtCallExpression.argument(name: String, index: Int): KtExpression? =
        (valueArguments.firstOrNull { it.getArgumentName()?.asName?.asString() == name }
            ?: valueArguments.getOrNull(index)?.takeUnless { it.isNamed() })?.getArgumentExpression()

    private companion object {
        val STATE_IN = setOf("kotlinx.coroutines.flow.stateIn")
        val FLOW_BUILDERS = setOf("kotlinx.coroutines.flow.flow", "kotlinx.coroutines.flow.flowOf")
        val LIFECYCLE_SCOPES = setOf("androidx.lifecycle.lifecycleScope", "androidx.lifecycle.viewModelScope")
        val SHARING_STARTED = setOf("kotlinx.coroutines.flow.SharingStarted")
    }
}
