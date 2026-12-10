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

import org.dmg.pmml.DataType;
import org.jpmml.evaluator.ModelEvaluator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TargetTest extends TranspilerTest {

	@Test
	public void evaluate() throws Exception {
		ModelEvaluator<?> evaluator = createModelEvaluator(new DataTypeTransformer("y", DataType.INTEGER));

		assertEquals(-2, evaluate(evaluator, -1d));
		assertEquals(1, evaluate(evaluator, 0.5d));
		assertEquals(5, evaluate(evaluator, 1.5d));
		assertEquals(10, evaluate(evaluator, 3d));

		evaluator = createModelEvaluator(new DataTypeTransformer("y", DataType.FLOAT));

		assertEquals(-2f, evaluate(evaluator, -1d));
		assertEquals(1f, evaluate(evaluator, 0.5d));
		assertEquals(5f, evaluate(evaluator, 1.5d));
		assertEquals(10f, evaluate(evaluator, 3d));

		evaluator = createModelEvaluator(new DataTypeTransformer("y", DataType.DOUBLE));

		assertEquals(-2d, evaluate(evaluator, -1d));
		assertEquals(1d, evaluate(evaluator, 0.5d));
		assertEquals(5d, evaluate(evaluator, 1.5d));
		assertEquals(10d, evaluate(evaluator, 3d));
	}

	static
	private Number evaluate(ModelEvaluator<?> evaluator, Double x){
		Map<String, ?> arguments = createArguments("x", x);

		Map<String, ?> results = evaluator.evaluate(arguments);

		return (Number)decode(results.get("y"));
	}
}