/*
 * Copyright (c) 2026 Villu Ruusmann
 *
 * This file is part of JPMML-Transpiler
 *
 * JPMML-Transpiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * JPMML-Transpiler is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with JPMML-Transpiler.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.jpmml.transpiler;

import java.util.Map;

import org.dmg.pmml.mining.Segmentation;
import org.jpmml.evaluator.MissingFieldValueException;
import org.jpmml.evaluator.ModelEvaluator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

public class MissingPredictionTreatmentTest extends TranspilerTest {

	@Test
	public void evaluate() throws Exception {
		ModelEvaluator<?> evaluator = createModelEvaluator();

		try {
			evaluate(evaluator, null);

			fail();
		} catch(MissingFieldValueException mfve){
			// Ignored
		}

		assertEquals("no event", evaluate(evaluator, 0d));
		assertEquals("event", evaluate(evaluator, 1d));

		evaluator = createModelEvaluator(new MissingPredictionTreatmentTransformer(Segmentation.MissingPredictionTreatment.RETURN_MISSING));

		assertEquals(null, evaluate(evaluator, null));

		assertEquals("no event", evaluate(evaluator, 0d));
		assertEquals("event", evaluate(evaluator, 1d));
	}

	static
	private String evaluate(ModelEvaluator<?> evaluator, Double x){
		Map<String, ?> arguments = createArguments("x", x);

		Map<String, ?> results = evaluator.evaluate(arguments);

		return (String)decode(results.get("y"));
	}
}