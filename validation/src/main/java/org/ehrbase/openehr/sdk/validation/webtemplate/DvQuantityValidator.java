/*
 * Copyright (c) 2022 vitasystems GmbH and Hannover Medical School.
 *
 * This file is part of project openEHR_SDK
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.ehrbase.openehr.sdk.validation.webtemplate;

import com.nedap.archie.aom.CAttribute;
import com.nedap.archie.aom.CComplexObject;
import com.nedap.archie.aom.OperationalTemplate;
import com.nedap.archie.rm.datavalues.quantity.DvQuantity;
import com.nedap.archie.rminfo.ArchieRMInfoLookup;
import com.nedap.archie.rmobjectvalidator.RMObjectValidationMessage;
import com.nedap.archie.rmobjectvalidator.RMObjectValidator;
import com.nedap.archie.rmobjectvalidator.ValidationConfiguration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.ehrbase.openehr.sdk.validation.ConstraintViolation;
import org.ehrbase.openehr.sdk.webtemplate.model.WebTemplateInput;
import org.ehrbase.openehr.sdk.webtemplate.model.WebTemplateInputValue;
import org.ehrbase.openehr.sdk.webtemplate.model.WebTemplateNode;

/**
 * {@link ConstraintValidator} that validates a <code>DV_QUANTITY</code> object.
 *
 * @see com.nedap.archie.rm.datavalues.quantity.DvQuantity
 * @since 1.7
 */
@SuppressWarnings("unused")
public class DvQuantityValidator implements ConstraintValidator<DvQuantity> {

    private static final ThreadLocal<RMObjectValidator> RM_VALIDATOR =
            ThreadLocal.withInitial(() -> new RMObjectValidator(
                    ArchieRMInfoLookup.getInstance(),
                    s -> null,
                    new ValidationConfiguration.Builder()
                            .validateInvariants(false)
                            .failOnUnknownTerminologyId(false)
                            .build()));

    private static final PrimitiveConstraintMapper CONSTRAINT_MAPPER = new PrimitiveConstraintMapper();

    /**
     * {@inheritDoc}
     */
    @Override
    public Class<DvQuantity> getAssociatedClass() {
        return DvQuantity.class;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<ConstraintViolation> validate(DvQuantity quantity, WebTemplateNode node) {

        CComplexObject definition = new CComplexObject();

        WebTemplateValidationUtils.findInputWithSuffix(node, "magnitude").ifPresent(input -> {
            CAttribute cMagnitude = new CAttribute("magnitude");
            cMagnitude.addChild(CONSTRAINT_MAPPER.mapInput(input));
            definition.addAttribute(cMagnitude);
        });

        WebTemplateValidationUtils.findInputWithSuffix(node, "unit").ifPresent(unitInput -> {
            CAttribute cUnit = new CAttribute("unit");
            cUnit.addChild(CONSTRAINT_MAPPER.mapTextInput(unitInput));
            definition.addAttribute(cUnit);

            WebTemplateValidationUtils.findInputValue(unitInput, quantity.getUnits())
                    .ifPresent(unitValue -> {
                        if (WebTemplateValidationUtils.hasValidationRange(unitValue)) {
                            CAttribute cRange = new CAttribute("range");
                            cRange.addChild(CONSTRAINT_MAPPER.mapRealInterval(
                                    unitValue.getValidation().getRange()));
                            definition.addAttribute(cRange);
                        }

                        if (WebTemplateValidationUtils.hasValidationPrecision(unitValue)
                                && quantity.getPrecision() != null) {
                            CAttribute cPrecision = new CAttribute("precision");
                            cPrecision.addChild(CONSTRAINT_MAPPER.mapRealInterval(
                                    unitValue.getValidation().getRange()));
                            definition.addAttribute(cPrecision);
                        }
                    });
        });

        if (definition.getAttributes().isEmpty()) {
            return Collections.emptyList();
        }

        OperationalTemplate template = new OperationalTemplate();
        template.setDefinition(definition);

        List<RMObjectValidationMessage> messages = RM_VALIDATOR.get().validate(template, quantity);
        if (messages.isEmpty()) {
            return Collections.emptyList();
        } else {
            return messages.stream()
                    .map(m -> new ConstraintViolation(node.getAqlPath() + '/' + m.getPath(), m.getMessage()))
                    .toList();
        }
    }

    private List<ConstraintViolation> validateUnit(String path, DvQuantity quantity, WebTemplateInput unitInput) {
        var cString = CONSTRAINT_MAPPER.mapTextInput(unitInput);
        var violations = PrimitiveConstraintValidator.validate(path, quantity.getUnits(), cString);

        if (!violations.isEmpty()) {
            return violations;
        }

        Optional<WebTemplateInputValue> inputValue =
                WebTemplateValidationUtils.findInputValue(unitInput, quantity.getUnits());

        return inputValue
                .map(unitValue -> ConstraintValidator.concat(
                        validateRange(path, quantity, unitValue), validatePrecision(path, quantity, unitValue)))
                .orElse(List.of());
    }

    private List<ConstraintViolation> validateRange(String path, DvQuantity quantity, WebTemplateInputValue unitValue) {
        if (WebTemplateValidationUtils.hasValidationRange(unitValue)) {
            return PrimitiveConstraintValidator.validate(
                    path,
                    quantity.getMagnitude(),
                    CONSTRAINT_MAPPER.mapRealInterval(unitValue.getValidation().getRange()));
        } else {
            return List.of();
        }
    }

    private List<ConstraintViolation> validatePrecision(
            String path, DvQuantity quantity, WebTemplateInputValue unitValue) {
        if (WebTemplateValidationUtils.hasValidationPrecision(unitValue) && quantity.getPrecision() != null) {
            return PrimitiveConstraintValidator.validate(
                    path,
                    quantity.getPrecision(),
                    CONSTRAINT_MAPPER.mapIntegerInterval(
                            unitValue.getValidation().getPrecision()));
        } else {
            return List.of();
        }
    }
}
