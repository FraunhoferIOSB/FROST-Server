/*
 * Copyright (C) 2024 Fraunhofer Institut IOSB, Fraunhoferstr. 1, D 76131
 * Karlsruhe, Germany.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package de.fraunhofer.iosb.ilt.statests.f01auth;

import de.fraunhofer.iosb.ilt.statests.ServerVersion;
import de.fraunhofer.iosb.ilt.statests.util.HTTPMethods;
import org.junit.jupiter.api.AfterAll;

/**
 * Runs the FineGrained Auth Tests using OpenID-Connect Auth with anonymous
 * read on the v1.1 API.
 */
public class FineGrainedAuthTestsOidcAnon11 extends FineGrainedAuthTestsOidc {

    public FineGrainedAuthTestsOidcAnon11() {
        super(ServerVersion.V_1_1, true);
    }

    @AfterAll
    static void stats() {
        FineGrainedAuthTestsOidc.cleanup();
        HTTPMethods.expectStats("FineGrainedAuthTestsOidcAnon11", 41, 210, 16, 51, 0);
    }
}
