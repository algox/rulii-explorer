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
package com.acme.order;

import com.acme.order.model.Customer;
import com.acme.order.model.Order;
import org.junit.jupiter.api.Test;
import org.rulii.bind.Bindings;
import org.rulii.decisiontable.Decision;
import org.rulii.registry.RuleRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The demo's decision tables and the flow that runs them, run: what the explorer shows is what they do. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class CheckoutQuoteTest {

    @Autowired
    private RuleRegistry registry;

    private static Bindings cart(String tier, String total, String country, String weight) {
        Customer customer = new Customer();
        customer.setTier(tier);
        Order order = new Order();
        order.setTotal(new BigDecimal(total));
        order.setOrderDate(LocalDate.of(2026, 12, 1));
        Bindings bindings = Bindings.builder().standard();
        bindings.bind("customer", customer);
        bindings.bind("order", order);
        bindings.bind("country", country);
        bindings.bind("parcelWeight", new BigDecimal(weight));
        bindings.bind("goodsKind", "TOYS");
        return bindings;
    }

    private Object quote(Bindings cart) {
        return registry.getRuleFlow("checkoutQuoteFlow").run(cart);
    }

    @Test
    void theFlowQuotesShipping() {
        assertEquals(new BigDecimal("0.00"), quote(cart("PLATINUM", "10", "DE", "30")));
        assertEquals(new BigDecimal("0.00"), quote(cart("STANDARD", "75", "US", "1")), "shipping.freeOver is 75 in the demo");
        assertEquals(new BigDecimal("2.50"), quote(cart("GOLD", "60", "US", "5")));
        assertEquals(new BigDecimal("4.99"), quote(cart("STANDARD", "60", "US", "2")));
        assertEquals(new BigDecimal("39.00"), quote(cart("STANDARD", "60", "FR", "25")), "no row: the default");
    }

    @Test
    void salesTaxReadsItsRowsFile() {
        Decision tax = (Decision) registry.getRuleSet("salesTax").run(cart("GOLD", "60", "US", "5"));
        assertEquals("US-NEW", tax.get("taxCode"));
    }
}
