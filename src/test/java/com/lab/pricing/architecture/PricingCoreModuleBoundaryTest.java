package com.lab.pricing.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PricingCoreModuleBoundaryTest {

    private static final Set<String> PRICING_CORE_PACKAGES =
            Set.of(
                    "com.lab.pricing.core.model",
                    "com.lab.pricing.core.pricing",
                    "com.lab.pricing.core.migration",
                    "com.lab.pricing.core.shadow",
                    "com.lab.pricing.core.fx");

    private static final ArchRule CORE_HAS_NO_ADAPTER_DEPENDENCIES =
            noClasses().should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..",
                    "jakarta.persistence..",
                    "com.lab.pricing.persistence..",
                    "com.lab.pricing.events..",
                    "com.lab.pricing.batch..");

    private static final ArchRule PRICING_CORE_PACKAGES_ARE_ACYCLIC =
            slices().matching("com.lab.pricing.core.(*)..").should().beFreeOfCycles();

    @Test
    void pricingCoreUsesExplicitAcyclicPackagesAndHasNoAdapterDependencies() {
        JavaClasses pricingCore = new ClassFileImporter().importPackages("com.lab.pricing.core");
        Set<String> packages = new HashSet<>();
        pricingCore.forEach(type -> packages.add(type.getPackageName()));

        assertFalse(pricingCore.isEmpty(), "The pricing core module must contain Java classes.");
        assertTrue(
                packages.containsAll(PRICING_CORE_PACKAGES),
                "Expected all core responsibility packages.");
        CORE_HAS_NO_ADAPTER_DEPENDENCIES.check(pricingCore);
        PRICING_CORE_PACKAGES_ARE_ACYCLIC.check(pricingCore);
    }
}
