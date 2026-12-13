package io.github.santimattius.structured.ktlint

import com.intellij.lang.ASTNode
import io.github.ktlint.core.rule.engine.core.api.ElementType.FUN
import io.github.ktlint.core.rule.engine.core.api.RuleId
import io.github.ktlint.core.rule.engine.core.api.RuleV2
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

internal class DirectLifecycleCollectionRule : RuleV2(
    ruleId = RuleId("$RULE_SET_ID:direct-lifecycle-collection"),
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
        val body = owner.bodyExpression as? KtBlockExpression ?: return
        for (statement in body.statements) {
            val expression = statement as? KtDotQualifiedExpression ?: continue
            val scope = expression.receiverExpression as? KtNameReferenceExpression ?: continue
            if (!scope.matchesWrittenName(scope.getReferencedName(), LIFECYCLE_SCOPE)) continue
            val launch = expression.selectorExpression as? KtCallExpression ?: continue
            if (!launch.matchesImportedSelector(LAUNCH) || launch.valueArgumentList?.arguments.orEmpty().isNotEmpty()) continue
            val block = launch.lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression ?: continue
            val collect = block.statements.singleOrNull() as? KtDotQualifiedExpression ?: continue
            val call = collect.selectorExpression as? KtCallExpression ?: continue
            if (call.matchesImportedSelector(COLLECT) && owner.hasWrittenFlowParameter(collect)) {
                emit(expression.node.startOffset, "[ARCH_002] Collect within repeatOnLifecycle instead of launching directly on lifecycleScope.")
            }
        }
    }

    private companion object {
        val LIFECYCLE_SCOPE = setOf("androidx.lifecycle.lifecycleScope")
        val LAUNCH = setOf("kotlinx.coroutines.launch")
        val COLLECT = setOf("kotlinx.coroutines.flow.collect")
    }
}
