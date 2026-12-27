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
import java.util.HashMap;
import java.util.Map;

import org.dmg.pmml.PMML;
import org.dmg.pmml.Visitor;
import org.jpmml.evaluator.EvaluatorUtil;
import org.jpmml.evaluator.ModelEvaluator;
import org.jpmml.evaluator.ModelEvaluatorBuilder;
import org.jpmml.evaluator.PMMLTransformer;
import org.jpmml.model.PMMLUtil;
import org.jpmml.model.resources.ResourceUtil;
import org.jpmml.model.visitors.MarkupInspector;
import org.jpmml.transpiler.testing.DefaultTranslationChecker;

abstract
public class TranspilerTest {

	public ModelEvaluator<?> createModelEvaluator(Visitor visitor) throws Exception {
		return createModelEvaluator(toPMMLTransformer(visitor));
	}

	public ModelEvaluator<?> createModelEvaluator(PMMLTransformer<?>... transformers) throws Exception {
		PMML javaPmml = transpile(transformers);

		ModelEvaluator<?> modelEvaluator = new ModelEvaluatorBuilder(javaPmml)
			.build();

		return modelEvaluator;
	}

	public PMML transpile(Visitor visitor) throws Exception {
		return transpile(toPMMLTransformer(visitor));
	}

	public PMML transpile(PMMLTransformer<?>... transformers) throws Exception {
		PMML xmlPmml;

		try(InputStream is = ResourceUtil.getStream(getClass())){
			xmlPmml = PMMLUtil.unmarshal(is);
		}

		for(PMMLTransformer<?> transformer : transformers){
			xmlPmml = transformer.apply(xmlPmml);
		}

		Transpiler transpiler = new InMemoryTranspiler(null);

		PMML javaPmml = transpiler.transpile(xmlPmml);

		MarkupInspector<?> inspector = new DefaultTranslationChecker();
		inspector.applyTo(javaPmml);

		return javaPmml;
	}

	static
	public Map<String, ?> createArguments(Object... objects){
		Map<String, Object> result = new HashMap<>();

		if(objects.length % 2 != 0){
			throw new IllegalArgumentException();
		}

		for(int i = 0; i < objects.length / 2; i++){
			Object key = objects[i * 2];
			Object value = objects[i * 2 + 1];

			result.put((String)key, value);
		}

		return result;
	}

	static
	public Object decode(Object value){
		return EvaluatorUtil.decode(value);
	}

	static
	private PMMLTransformer<RuntimeException> toPMMLTransformer(Visitor visitor){
		PMMLTransformer<RuntimeException> result = new PMMLTransformer<>(){

			@Override
			public PMML apply(PMML pmml){
				visitor.applyTo(pmml);

				return pmml;
			}
		};

		return result;
	}
}