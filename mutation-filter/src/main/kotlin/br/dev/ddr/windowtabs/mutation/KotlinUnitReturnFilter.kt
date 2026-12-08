package br.dev.ddr.windowtabs.mutation

import org.pitest.bytecode.analysis.ClassTree
import org.pitest.mutationtest.build.InterceptorType
import org.pitest.mutationtest.build.MutationInterceptor
import org.pitest.mutationtest.engine.Mutater
import org.pitest.mutationtest.engine.MutationDetails

private const val NULL_RETURN: String = "org.pitest.mutationtest.engine.gregor.mutators.returns.NullReturnValsMutator"

private const val RETURNS_UNIT: String = ")Lkotlin/Unit;"

/**
 * Drops the mutants that make a Kotlin lambda of type `() -> Unit` return null. The compiler writes that lambda as a
 * method returning the `Unit` object, which every caller throws away, so no test can tell the mutant from the code.
 * A function declared to return `Unit` compiles to a void method and never gets this mutant.
 */
public class KotlinUnitReturnFilter : MutationInterceptor {
    override fun type(): InterceptorType = InterceptorType.FILTER

    override fun begin(clazz: ClassTree?): Unit = Unit

    override fun intercept(
        mutations: Collection<MutationDetails>,
        mutater: Mutater?,
    ): Collection<MutationDetails> = mutations.filterNot(::returnsNullForUnit)

    override fun end(): Unit = Unit

    private fun returnsNullForUnit(mutation: MutationDetails): Boolean =
        mutation.mutator == NULL_RETURN &&
            mutation.id.location.methodDesc
                .endsWith(RETURNS_UNIT)
}
