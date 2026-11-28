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
package org.jpmml.translator.tree;

import java.util.List;

import com.sun.codemodel.JArray;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JType;
import org.jpmml.translator.ArraySetManager;
import org.jpmml.translator.TranslationContext;

abstract
class ListArraySetManager extends ArraySetManager<List<Number>> implements Scorer<List<Number>> {

	ListArraySetManager(JType componentType, String name){
		super(componentType, name);
	}

	@Override
	public void yield(List<Number> values, TranslationContext context){
		context._return(createIndexExpression(values));
	}

	@Override
	public void yieldIf(JExpression expression, List<Number> values, TranslationContext context){
		context._returnIf(expression, createIndexExpression(values));
	}

	@Override
	public JExpression createExpression(List<Number> values){
		JType componentType = getComponentType();

		JArray array = JExpr.newArray(componentType.elementType());

		for(Number value : values){
			JExpression elementExpr = ScorerUtil.format(value);

			array = array.add(elementExpr);
		}

		return array;
	}

	public JExpression createIndexExpression(List<Number> values){

		if(values == null){
			return ListArraySetManager.RESULT_MISSING;
		}

		return JExpr.lit(getOrInsert(values));
	}

	public Number[][] getValues(){
		List<List<Number>> elements = getElements();

		Number[][] result = elements.stream()
			.map(element -> element.toArray(new Number[element.size()]))
			.toArray(Number[][]::new);

		return result;
	}

	public static final JExpression RESULT_MISSING = JExpr.lit(-1);
}