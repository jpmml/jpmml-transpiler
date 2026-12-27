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
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import com.sun.codemodel.JType;
import org.dmg.pmml.ScoreDistribution;
import org.dmg.pmml.tree.Node;
import org.jpmml.evaluator.Value;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.ValueMap;
import org.jpmml.evaluator.ValueUtil;
import org.jpmml.model.InvalidElementListException;

public class NodeMultiScoreDistributionManager<V extends Number> extends ListArraySetManager {

	private ValueFactory<V> valueFactory = null;

	private Map<String, List<?>> targetCategories = null;


	public NodeMultiScoreDistributionManager(ValueFactory<V> valueFactory, JType componentType, String name, Map<String, List<?>> targetCategories){
		super(componentType, name);

		setValueFactory(valueFactory);
		setTargetCategories(targetCategories);
	}

	@Override
	public List<Number> prepare(Node node){
		ValueFactory<V> valueFactory = getValueFactory();

		if(!node.hasScoreDistributions()){
			return null;
		}

		ListMultimap<String, ScoreDistribution> targetFieldScoreDistributions = ArrayListMultimap.create();

		List<ScoreDistribution> scoreDistributions = node.getScoreDistributions();
		for(ScoreDistribution scoreDistribution : scoreDistributions){
			String targetFieldName = scoreDistribution.requireTargetField();

			targetFieldScoreDistributions.put(targetFieldName, scoreDistribution);
		}

		List<Number> result = new ArrayList<>();

		Map<String, List<?>> targetCategories = getTargetCategories();
		for(Map.Entry<String, List<?>> entry : targetCategories.entrySet()){
			String targetFieldName = entry.getKey();
			List<?> categories = entry.getValue();

			List<ScoreDistribution> targetScoreDistributions = targetFieldScoreDistributions.get(targetFieldName);
			if(targetScoreDistributions.isEmpty()){
				throw new InvalidElementListException(scoreDistributions);
			}

			ValueMap<Object, V> probabilityMap = NodeScoreDistributionManager.createProbabilityMap(valueFactory, targetScoreDistributions);

			ValueUtil.normalizeSimpleMax(probabilityMap.values());

			for(Object category : categories){
				Value<V> value = probabilityMap.get(category);
				if(value == null){
					value = valueFactory.newValue(0d);
				}

				result.add(value.getValue());
			}
		}

		return result;
	}

	public ValueFactory<V> getValueFactory(){
		return this.valueFactory;
	}

	private void setValueFactory(ValueFactory<V> valueFactory){
		this.valueFactory = Objects.requireNonNull(valueFactory);
	}

	public Map<String, List<?>> getTargetCategories(){
		return this.targetCategories;
	}

	private void setTargetCategories(Map<String, List<?>> targetCategories){
		this.targetCategories = Objects.requireNonNull(targetCategories);
	}
}