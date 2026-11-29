/*
 * This software is licensed under the Apache 2 license, quoted below.
 *
 * Copyright (c) 1999-2026, Algorithmx Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.rulii.explorer.boot.ui;

import org.springframework.http.CacheControl;

import java.time.Duration;

/**
 * What the Spring MVC and the WebFlux configurations share about serving the UI's assets. It
 * depends on neither web stack, so a configuration of one stack never has to load a class of
 * the other to read it: an application has Spring MVC or WebFlux, rarely both.
 *
 * @author Algorithmx Development Team
 * @since 1.2
 */
final class UiAssets {

    /** The assets live under a versioned path, so a browser may keep them for a year. */
    static final CacheControl CACHE = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private UiAssets() {
        super();
    }
}
