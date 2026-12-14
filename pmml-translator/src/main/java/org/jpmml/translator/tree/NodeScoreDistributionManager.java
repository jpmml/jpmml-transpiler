/*
 * Copyright (c) 2019 Villu Ruusmann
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
import java.util.Objects;

import com.sun.codemodel.JType;
import org.dmg.pmml.ScoreDistribution;
import org.dmg.pmml.tree.Node;
import org.jpmml.evaluator.Value;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.ValueMap;
import org.jpmml.evaluator.ValueUtil;

public class NodeScoreDistributionManager<V extends Number> extends ListArraySetManager {

	private ValueFactory<V> valueFactory = null;

	private List<?> categories = null;


	public NodeScoreDistributionManager(ValueFactory<V> valueFactory, JType componentType, String name, List<?> categories){
		super(componentType, name);

		setValueFactory(valueFactory);
		setCategories(categories);
	}

	@Override
	public List<Number> prepare(Node node){
		ValueFactory<V> valueFactory = getValueFactory();

		if(!node.hasScoreDistributions()){
			return null;
		}

		ValueMap<Object, V> probabilityMap = new ValueMap<>();

		List<ScoreDistribution> scoreDistributions = node.getScoreDistributions();
		for(ScoreDistribution scoreDistribution : scoreDistributions){
			Number recordCount = scoreDistribution.requireRecordCount();

			Object category = scoreDistribution.requireValue();
			Value<V> value = valueFactory.newValue(recordCount);

			probabilityMap.put(category, value);
		}

		ValueUtil.normalizeSimpleMax(probabilityMap.values());

		List<Number> result = new ArrayList<>();

		List<?> categories = getCategories();
		for(Object category : categories){
			Value<V> value = probabilityMap.get(category);
			if(value == null){
				value = valueFactory.newValue(0d);
			}

			result.add(value.getValue());
		}

		return result;
	}

	public ValueFactory<V> getValueFactory(){
		return this.valueFactory;
	}

	private void setValueFactory(ValueFactory<V> valueFactory){
		this.valueFactory = Objects.requireNonNull(valueFactory);
	}

	public List<?> getCategories(){
		return this.categories;
	}

	private void setCategories(List<?> categories){
		this.categories = Objects.requireNonNull(categories);
	}
}