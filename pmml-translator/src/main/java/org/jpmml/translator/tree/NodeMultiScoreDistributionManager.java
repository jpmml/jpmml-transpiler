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

import com.sun.codemodel.JType;
import org.dmg.pmml.ScoreDistribution;
import org.dmg.pmml.tree.Node;
import org.jpmml.evaluator.Value;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.ValueMap;
import org.jpmml.evaluator.ValueUtil;
import org.jpmml.model.InvalidElementListException;

abstract
public class NodeMultiScoreDistributionManager<V extends Number> extends ListArraySetManager {

	private Map<String, Object[]> targetCategories = null;


	public NodeMultiScoreDistributionManager(JType componentType, String name, Map<String, Object[]> targetCategories){
		super(componentType, name);

		setTargetCategories(targetCategories);
	}

	abstract
	public ValueFactory<V> getValueFactory();

	@Override
	public List<Number> prepare(Node node){
		ValueFactory<V> valueFactory = getValueFactory();

		if(!node.hasScoreDistributions()){
			return null;
		}

		Map<String, ValueMap<Object, V>> probabilityMaps = new LinkedHashMap<>();

		List<ScoreDistribution> scoreDistributions = node.getScoreDistributions();
		for(ScoreDistribution scoreDistribution : scoreDistributions){
			String targetFieldName = scoreDistribution.requireTargetField();

			ValueMap<Object, V> probabilityMap = probabilityMaps.get(targetFieldName);
			if(probabilityMap == null){
				probabilityMap = new ValueMap<>();

				probabilityMaps.put(targetFieldName, probabilityMap);
			}

			Number recordCount = scoreDistribution.requireRecordCount();

			Object category = scoreDistribution.requireValue();
			Value<V> value = valueFactory.newValue(recordCount);

			probabilityMap.put(category, value);
		}

		List<Number> result = new ArrayList<>();

		Map<String, Object[]> targetCategories = getTargetCategories();
		for(Map.Entry<String, Object[]> entry : targetCategories.entrySet()){
			String targetFieldName = entry.getKey();
			Object[] categories = entry.getValue();

			ValueMap<Object, V> probabilityMap = probabilityMaps.get(targetFieldName);
			if(probabilityMap == null){
				throw new InvalidElementListException(scoreDistributions);
			}

			ValueUtil.normalizeSimpleMax(probabilityMap.values());

			for(int i = 0; i < categories.length; i++){
				Object category = categories[i];
				Value<V> value = probabilityMap.get(category);
				if(value == null){
					value = valueFactory.newValue(0d);
				}

				result.add(value.getValue());
			}
		}

		return result;
	}

	public Map<String, Object[]> getTargetCategories(){
		return this.targetCategories;
	}

	private void setTargetCategories(Map<String, Object[]> targetCategories){
		this.targetCategories = Objects.requireNonNull(targetCategories);
	}
}