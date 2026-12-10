// Copyright 2026 The Bazel Authors. All rights reserved.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//    http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.github.bazelbuild.rules_jvm_external.resolver;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ResolutionRequestTest {

  @Test
  public void emptyExtensionIsNotExplicitPackaging() {
    ResolutionRequest request = new ResolutionRequest();

    request.addArtifact("com.example:sample::1.0");
    request.addArtifact("com.example:sample:::1.0");

    assertFalse(request.getDependencies().get(0).isPackagingExplicit());
    assertFalse(request.getDependencies().get(1).isPackagingExplicit());
  }

  @Test
  public void extensionNamedInCoordinateStringIsExplicitPackaging() {
    ResolutionRequest request = new ResolutionRequest();

    request.addArtifact("com.example:sample:jar:1.0");
    request.addArtifact("com.example:sample:aar:1.0");

    // An explicit "jar" overrides packaging published in the POM.
    assertTrue(request.getDependencies().get(0).isPackagingExplicit());
    assertTrue(request.getDependencies().get(1).isPackagingExplicit());
  }
}
