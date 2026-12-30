package com.klmin.eodiya

import com.klmin.eodiya.testing.HexagonalRules
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.junit.AnalyzeClasses
import com.tngtech.archunit.junit.ArchTest
import com.tngtech.archunit.junit.ArchTests

@AnalyzeClasses(
    packages = ["com.klmin.eodiya"],
    importOptions = [ImportOption.DoNotIncludeTests::class, ImportOption.DoNotIncludeGradleTestFixtures::class],
)
class ArchitectureTest {
    companion object {
        @ArchTest
        @JvmField
        val hexagonal: ArchTests = ArchTests.`in`(HexagonalRules::class.java)
    }
}
