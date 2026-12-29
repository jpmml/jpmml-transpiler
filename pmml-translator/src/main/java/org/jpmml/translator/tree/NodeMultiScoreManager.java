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
import org.dmg.pmml.Score;
import org.dmg.pmml.tree.Node;
import org.jpmml.model.InvalidElementListException;

public class NodeMultiScoreManager extends ListArraySetManager {

	private List<String> targetFieldNames = null;


	public NodeMultiScoreManager(JType componentType, String name, List<String> targetFieldNames){
		super(componentType, name);

		setTargetFieldNames(targetFieldNames);
	}

	@Override
	public List<Number> prepare(Node node){
		List<String> targetFieldNames = getTargetFieldNames();

		if(!node.hasScores()){
			return null;
		}

		List<Score> scores = node.getScores();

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

	public List<String> getTargetFieldNames(){
		return this.targetFieldNames;
	}

	private void setTargetFieldNames(List<String> targetFieldNames){
		this.targetFieldNames = Objects.requireNonNull(targetFieldNames);
	}
}