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
package org.rulii.explorer.web;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What {@link ExplorerHandler} answers: for the web server to send as it is. A {@code HEAD} request gets the same
 * without the body.
 *
 * @param status  the HTTP status.
 * @param headers the headers, {@code Content-Type} among them when there is a body; the server adds the length.
 * @param body    the body; empty when there is none, never null. Not a copy: later answers may share it, so do not change it.
 *
 * @author Algorithmx Development Team
 * @since 1.3
 */
public record ExplorerResponse(int status, Map<String, String> headers, byte[] body) {

    public ExplorerResponse {
        headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
    }
}
