package br.dev.ddr.windowtabs.mutation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pitest.mutationtest.build.MutationInterceptorFactory
import org.pitest.plugin.Feature
import java.util.ServiceLoader

class KotlinUnitReturnFilterFactoryTest {
    private val factory = KotlinUnitReturnFilterFactory()

    @Test
    fun `describes what it filters`() {
        assertEquals("Filters null returns from Kotlin lambdas of type () -> Unit", factory.description())
    }

    @Test
    fun `provides a feature that is on by default`() {
        val feature: Feature = factory.provides()

        assertEquals("fkunit", feature.name())
        assertEquals(factory.description(), feature.description())
        assertTrue(feature.isOnByDefault)
    }

    @Test
    fun `creates the filter`() {
        assertEquals(KotlinUnitReturnFilter::class.java, factory.createInterceptor(null).javaClass)
    }

    @Test
    fun `is registered as a PIT plugin`() {
        val registered: List<Class<*>> =
            ServiceLoader
                .load(MutationInterceptorFactory::class.java)
                .map { found: MutationInterceptorFactory -> found.javaClass }

        assertTrue(KotlinUnitReturnFilterFactory::class.java in registered)
    }
}
