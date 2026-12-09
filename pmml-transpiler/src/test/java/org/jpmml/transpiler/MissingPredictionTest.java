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

import java.io.InputStream;
import java.util.Collections;
import java.util.Map;

import org.dmg.pmml.PMML;
import org.jpmml.evaluator.Evaluator;
import org.jpmml.evaluator.EvaluatorUtil;
import org.jpmml.evaluator.ModelEvaluatorBuilder;
import org.jpmml.model.PMMLUtil;
import org.jpmml.model.resources.ResourceUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class MissingPredictionTest {

	@Test
	public void evaluate() throws Exception {
		PMML xmlPmml;

		try(InputStream is = ResourceUtil.getStream(MissingPredictionTest.class)){
			xmlPmml = PMMLUtil.unmarshal(is);
		}

		Transpiler transpiler = new InMemoryTranspiler(null);

		PMML javaPmml = transpiler.transpile(xmlPmml);

		Evaluator evaluator = new ModelEvaluatorBuilder(javaPmml)
			.build();

		assertEquals(null, evaluate(evaluator, null));

		assertEquals(0, evaluate(evaluator, 0d));
		assertEquals(1, evaluate(evaluator, 1d));
	}

	static
	private Integer evaluate(Evaluator evaluator, Double x){
		Map<String, ?> arguments = Collections.singletonMap("x", x);

		Map<String, ?> results = evaluator.evaluate(arguments);

		return (Integer)EvaluatorUtil.decode(results.get("y"));
	}
}