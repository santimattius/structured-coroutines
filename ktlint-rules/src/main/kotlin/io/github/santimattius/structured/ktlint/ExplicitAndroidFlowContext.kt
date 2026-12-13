package io.github.santimattius.structured.ktlint

import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType

private val ANDROID_OWNERS = setOf(
    "androidx.activity.ComponentActivity",
    "androidx.appcompat.app.AppCompatActivity",
    "androidx.fragment.app.Fragment",
)
private val FLOW_TYPES = setOf("kotlinx.coroutines.flow.Flow", "kotlinx.coroutines.flow.StateFlow", "kotlinx.coroutines.flow.SharedFlow")

internal fun KtNamedFunction.hasExplicitAndroidOwner(): Boolean {
    val owner = (parent as? KtClassBody)?.parent as? KtClassOrObject ?: return false
    return owner.superTypeListEntries.any { it.matchesWrittenName(it.typeReference?.typeElement.explicitName(), ANDROID_OWNERS) }
}

internal fun KtNamedFunction.hasWrittenFlowParameter(expression: KtDotQualifiedExpression): Boolean {
    val name = (expression.receiverExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return false
    val type = valueParameters.singleOrNull { it.name == name }?.typeReference ?: return false
    val block = bodyExpression as? KtBlockExpression ?: return false
    if (block.statements.filterIsInstance<KtNamedDeclaration>().any { it.name == name && it.textOffset < expression.textOffset }) {
        return false
    }
    return type.typeElement !is KtNullableType && type.matchesWrittenName(type.typeElement.explicitName(), FLOW_TYPES)
}
