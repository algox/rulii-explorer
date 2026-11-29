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

import com.acme.order.model.Item;
import com.acme.order.model.Order;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The demo's order is not only described, it validates: its constraints, its {@code @Expr} and
 * the {@code ConsistentDatesRule} that {@code @Validate} attaches all run when the application's
 * {@link Validator} is asked.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class OrderValidationTest {

    @Autowired
    private Validator validator;

    private static Order order(LocalDate orderDate, LocalDate requestedDeliveryDate) {
        Item item = new Item();
        item.setSku("SKU-1");
        item.setPrice(new BigDecimal("19.99"));
        item.setQuantity(2);

        Order order = new Order();
        order.setId("ORD-1");
        order.setTotal(new BigDecimal("39.98"));
        order.setShippingAddress("1 Main Street");
        order.setOrderDate(orderDate);
        order.setRequestedDeliveryDate(requestedDeliveryDate);
        order.setItems(List.of(item));
        return order;
    }

    @Test
    void aWellFormedOrderHasNoViolations() {
        LocalDate today = LocalDate.now();
        Set<ConstraintViolation<Order>> violations = validator.validate(order(today.minusDays(1), today.plusDays(7)));
        assertTrue(violations.isEmpty(), () -> violations.toString());
    }

    @Test
    void aDeliveryDateBeforeTheOrderDateIsReported() {
        LocalDate today = LocalDate.now();
        Set<ConstraintViolation<Order>> violations = validator.validate(order(today.minusDays(1), today.minusDays(5)));
        assertEquals(Set.of("must be a future date", "The requested delivery date is before the order date."),
                violations.stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet()));
    }
}
