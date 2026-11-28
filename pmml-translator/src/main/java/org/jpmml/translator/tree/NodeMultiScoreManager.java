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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.sun.codemodel.JArray;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JType;
import org.dmg.pmml.Score;
import org.dmg.pmml.tree.Node;
import org.jpmml.model.InvalidElementListException;
import org.jpmml.translator.ArraySetManager;
import org.jpmml.translator.TranslationContext;

public class NodeMultiScoreManager extends ArraySetManager<List<Number>> implements Scorer<List<Number>> {

	private List<String> targetFieldNames = null;


	public NodeMultiScoreManager(JType componentType, String name, List<String> targetFieldNames){
		super(componentType, name);

		setTargetFieldNames(targetFieldNames);
	}

	@Override
	public List<Number> prepare(Node node){
		List<String> targetFieldNames = getTargetFieldNames();

		List<Score> scores = node.requireScores();

		if(scores.size() != targetFieldNames.size()){
			throw new InvalidElementListException(scores);
		}

		Map<String, Number> scoreMap = new LinkedHashMap<>();

		for(Score score : scores){
			String targetFieldName = score.requireTargetField();
			Number value = (Number)score.requireValue();

			scoreMap.put(targetFieldName, value);
		}

		List<Number> result = new ArrayList<>();

		for(String targetFieldName : targetFieldNames){
			Number value = scoreMap.get(targetFieldName);

			if(value == null){
				throw new InvalidElementListException(scores);
			}

			result.add(value);
		}

		return result;
	}

	@Override
	public void yield(List<Number> scores, TranslationContext context){
		context._return(createIndexExpression(scores));
	}

	@Override
	public void yieldIf(JExpression expression, List<Number> scores, TranslationContext context){
		context._returnIf(expression, createIndexExpression(scores));
	}

	@Override
	public JExpression createExpression(List<Number> scores){
		JType componentType = getComponentType();

		JArray array = JExpr.newArray(componentType.elementType());

		for(Number score : scores){
			JExpression elementExpr = ScorerUtil.format(score);

			array = array.add(elementExpr);
		}

		return array;
	}

	public JExpression createIndexExpression(List<Number> scores){

		if(scores == null){
			return NodeMultiScoreManager.RESULT_MISSING;
		}

		return JExpr.lit(getOrInsert(scores));
	}

	public Number[][] getValues(){
		List<List<Number>> elements = getElements();

		Number[][] result = elements.stream()
			.map(element -> element.toArray(new Number[element.size()]))
			.toArray(Number[][]::new);

		return result;
	}

	public List<String> getTargetFieldNames(){
		return this.targetFieldNames;
	}

	private void setTargetFieldNames(List<String> targetFieldNames){
		this.targetFieldNames = Objects.requireNonNull(targetFieldNames);
	}

	public static final JExpression RESULT_MISSING = JExpr.lit(-1);
}