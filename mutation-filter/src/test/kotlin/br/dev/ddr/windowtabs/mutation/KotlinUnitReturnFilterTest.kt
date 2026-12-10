package br.dev.ddr.windowtabs.mutation

import org.junit.Assert.assertEquals
import org.junit.Test
import org.pitest.classinfo.ClassName
import org.pitest.mutationtest.build.InterceptorType
import org.pitest.mutationtest.engine.Location
import org.pitest.mutationtest.engine.MutationDetails
import org.pitest.mutationtest.engine.MutationIdentifier

private const val NULL_RETURN: String = "org.pitest.mutationtest.engine.gregor.mutators.returns.NullReturnValsMutator"

private const val VOID_CALL: String = "org.pitest.mutationtest.engine.gregor.mutators.VoidMethodCallMutator"

private const val UNIT_LAMBDA: String = "(Lcom/example/Parser;)Lkotlin/Unit;"

private const val STRING_FUNCTION: String = "()Ljava/lang/String;"

class KotlinUnitReturnFilterTest {
    private val filter = KotlinUnitReturnFilter()

    @Test
    fun `is a filter, which PIT runs after the mutants are found`() {
        assertEquals(InterceptorType.FILTER, filter.type())
    }

    @Test
    fun `drops the null return of a lambda that returns Unit`() {
        assertEquals(emptyList<MutationDetails>(), kept(mutant(NULL_RETURN, UNIT_LAMBDA)))
    }

    @Test
    fun `keeps the null return of a function that returns a value`() {
        val mutant: MutationDetails = mutant(NULL_RETURN, STRING_FUNCTION)

        assertEquals(listOf(mutant), kept(mutant))
    }

    @Test
    fun `keeps every other mutant of a lambda that returns Unit`() {
        val mutant: MutationDetails = mutant(VOID_CALL, UNIT_LAMBDA)

        assertEquals(listOf(mutant), kept(mutant))
    }

    @Test
    fun `keeps the mutants around the one it drops, in their order`() {
        val first: MutationDetails = mutant(VOID_CALL, UNIT_LAMBDA)
        val last: MutationDetails = mutant(NULL_RETURN, STRING_FUNCTION)

        assertEquals(listOf(first, last), kept(first, mutant(NULL_RETURN, UNIT_LAMBDA), last))
    }

    @Test
    fun `has nothing to do before and after a class`() {
        filter.begin(null)
        filter.end()

        assertEquals(emptyList<MutationDetails>(), kept())
    }

    private fun kept(vararg mutants: MutationDetails): Collection<MutationDetails> {
        val found: List<MutationDetails> = mutants.toList()

        return filter.intercept(found, null)
    }

    private fun mutant(
        mutator: String,
        methodDescriptor: String,
    ): MutationDetails {
        val parser: ClassName = ClassName.fromString("com.example.Parser")
        val location: Location = Location.location(parser, "rule", methodDescriptor)

        return MutationDetails(MutationIdentifier(location, 0, mutator), "Parser.kt", "a mutant", 1, 0)
    }
}
