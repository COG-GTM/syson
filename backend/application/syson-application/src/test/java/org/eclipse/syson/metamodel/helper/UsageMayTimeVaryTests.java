/*******************************************************************************
 * Copyright (c) 2026 Obeo.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Obeo - initial API and implementation
 *******************************************************************************/
package org.eclipse.syson.metamodel.helper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.sirius.components.emf.services.JSONResourceFactory;
import org.eclipse.sirius.emfjson.resource.JsonResource;
import org.eclipse.syson.application.configuration.SysONDefaultLibrariesConfiguration;
import org.eclipse.syson.application.configuration.SysONLoadDefaultLibrariesOnApplicationStartConfiguration;
import org.eclipse.syson.sysml.ActionUsage;
import org.eclipse.syson.sysml.AttributeUsage;
import org.eclipse.syson.sysml.Namespace;
import org.eclipse.syson.sysml.Package;
import org.eclipse.syson.sysml.PartDefinition;
import org.eclipse.syson.sysml.PartUsage;
import org.eclipse.syson.sysml.SysmlFactory;
import org.eclipse.syson.sysml.Usage;
import org.eclipse.syson.sysml.util.LibraryNamespaceProvider;
import org.eclipse.syson.sysml.util.ModelBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests {@link Usage#isMayTimeVary()} against the standard libraries, with and without a registered
 * {@link LibraryNamespaceProvider}.
 *
 * @author Devin
 */
public class UsageMayTimeVaryTests {

    private static List<Resource> standardLibraries;

    private final ModelBuilder builder = new ModelBuilder();

    private ResourceSet resourceSet;

    private PartUsage compositePart;

    private PartUsage referentialPart;

    private PartUsage portionPart;

    private ActionUsage compositeAction;

    private AttributeUsage attribute;

    private PartUsage partInPackage;

    @AfterAll
    public static void afterAll() {
        standardLibraries = null;
    }

    @BeforeAll
    public static void beforeAll() {
        standardLibraries = new ArrayList<>(new SysONDefaultLibrariesConfiguration(new SysONLoadDefaultLibrariesOnApplicationStartConfiguration()).getLibrariesResourceSet().getResources());
    }

    @BeforeEach
    public void beforeEach() {
        this.resourceSet = new ResourceSetImpl();
        this.resourceSet.getResources().addAll(standardLibraries);

        JsonResource resource = new JSONResourceFactory().createResource(URI.createURI("fakeURI://mayTimeVary.sysml"));
        this.resourceSet.getResources().add(resource);
        Namespace rootNamespace = SysmlFactory.eINSTANCE.createNamespace();
        resource.getContents().add(rootNamespace);

        Package pkg = this.builder.createInWithName(Package.class, rootNamespace, "Pkg");
        PartDefinition vehicle = this.builder.createInWithName(PartDefinition.class, pkg, "Vehicle");

        this.compositePart = this.builder.createInWithName(PartUsage.class, vehicle, "engine");
        this.compositePart.setIsComposite(true);

        this.referentialPart = this.builder.createInWithName(PartUsage.class, vehicle, "driver");
        this.referentialPart.setIsComposite(false);

        this.portionPart = this.builder.createInWithName(PartUsage.class, vehicle, "phase");
        this.portionPart.setIsComposite(true);
        this.portionPart.setIsPortion(true);

        this.compositeAction = this.builder.createInWithName(ActionUsage.class, vehicle, "drive");
        this.compositeAction.setIsComposite(true);

        this.attribute = this.builder.createInWithName(AttributeUsage.class, vehicle, "mass");

        this.partInPackage = this.builder.createInWithName(PartUsage.class, pkg, "standalone");
        this.partInPackage.setIsComposite(true);
    }

    @Test
    @DisplayName("GIVEN usages in a ResourceSet with a registered LibraryNamespaceProvider, WHEN computing isMayTimeVary, THEN it uses the provider and matches the spec derivation using local name resolution")
    public void withRegisteredLibraryNamespaceProvider() {
        CountingLibraryNamespaceProvider provider = new CountingLibraryNamespaceProvider(this.resourceSet);
        this.resourceSet.eAdapters().add(provider);
        for (Resource r : standardLibraries) {
            provider.addImmutableLibrariesNamespaces(r);
        }
        this.assertExpectedValues();
        assertThat(provider.lookups).isPositive();
    }

    @Test
    @DisplayName("GIVEN a stale LibraryNamespaceProvider caching library types from another ResourceSet, WHEN computing isMayTimeVary, THEN it falls back to local name resolution")
    public void withStaleLibraryNamespaceProvider() {
        LibraryNamespaceProvider staleProvider = new LibraryNamespaceProvider(this.resourceSet);
        for (Resource r : new SysONDefaultLibrariesConfiguration(new SysONLoadDefaultLibrariesOnApplicationStartConfiguration()).getLibrariesResourceSet().getResources()) {
            staleProvider.addImmutableLibrariesNamespaces(r);
        }
        this.resourceSet.eAdapters().add(staleProvider);
        assertThat(staleProvider.getNamespaceFromLibrary("Occurrences::Occurrence").eResource().getResourceSet()).isNotSameAs(this.resourceSet);
        this.assertMatchesLocalResolution();
    }

    @Test
    @DisplayName("GIVEN usages in a ResourceSet without LibraryNamespaceProvider, WHEN computing isMayTimeVary, THEN it falls back to local name resolution")
    public void withoutLibraryNamespaceProvider() {
        assertThat(LibraryNamespaceProvider.get(this.resourceSet)).isNull();
        this.assertExpectedValues();
    }

    private void assertExpectedValues() {
        assertThat(this.compositePart.isMayTimeVary()).isTrue();
        assertThat(this.referentialPart.isMayTimeVary()).isFalse();
        assertThat(this.portionPart.isMayTimeVary()).isFalse();
        assertThat(this.compositeAction.isMayTimeVary()).isFalse();
        assertThat(this.attribute.isMayTimeVary()).isFalse();
        assertThat(this.partInPackage.isMayTimeVary()).isFalse();
        this.assertMatchesLocalResolution();
    }

    private void assertMatchesLocalResolution() {
        for (Usage usage : List.of(this.compositePart, this.referentialPart, this.portionPart, this.compositeAction, this.attribute, this.partInPackage)) {
            assertThat(usage.isMayTimeVary()).as(usage.getName()).isEqualTo(this.localResolutionMayTimeVary(usage));
        }
    }

    private boolean localResolutionMayTimeVary(Usage usage) {
        boolean isMayTimeVary = usage.getOwningType() != null;
        isMayTimeVary = isMayTimeVary && usage.getOwningType().specializesFromLibrary("Occurrences::Occurrence");
        isMayTimeVary = isMayTimeVary && !usage.isIsPortion();
        isMayTimeVary = isMayTimeVary && !usage.specializesFromLibrary("Links::SelfLink");
        isMayTimeVary = isMayTimeVary && !usage.specializesFromLibrary("Occurrences::HappensLink");
        isMayTimeVary = isMayTimeVary && usage.isIsComposite() && !usage.specializesFromLibrary("Actions::Action");
        return isMayTimeVary;
    }

    /**
     * Counts the library lookups to check that {@link Usage#isMayTimeVary()} goes through the provider.
     */
    private static final class CountingLibraryNamespaceProvider extends LibraryNamespaceProvider {

        private int lookups;

        CountingLibraryNamespaceProvider(ResourceSet resourceSet) {
            super(resourceSet);
        }

        @Override
        public Namespace getNamespaceFromLibrary(String qualifiedName) {
            this.lookups++;
            return super.getNamespaceFromLibrary(qualifiedName);
        }
    }
}
