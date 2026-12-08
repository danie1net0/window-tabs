package br.dev.ddr.windowtabs.mutation

import org.pitest.mutationtest.build.InterceptorParameters
import org.pitest.mutationtest.build.MutationInterceptor
import org.pitest.mutationtest.build.MutationInterceptorFactory
import org.pitest.plugin.Feature

/** Registers [KotlinUnitReturnFilter] with PIT as the feature `FKUNIT`, which is on unless a run turns it off. */
public class KotlinUnitReturnFilterFactory : MutationInterceptorFactory {
    override fun description(): String = "Filters null returns from Kotlin lambdas of type () -> Unit"

    override fun provides(): Feature = Feature.named("FKUNIT").withOnByDefault(true).withDescription(description())

    override fun createInterceptor(parameters: InterceptorParameters?): MutationInterceptor = KotlinUnitReturnFilter()
}
