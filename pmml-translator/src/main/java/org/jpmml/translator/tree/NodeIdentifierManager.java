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
import java.util.Objects;

import com.google.common.collect.BiMap;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JType;
import org.dmg.pmml.tree.Node;
import org.jpmml.translator.ArraySetManager;

public class NodeIdentifierManager<E, M extends ArraySetManager<E> & Scorer<E>> extends ScalarArraySetManager<Node> {

	private BiMap<String, Node> entityRegistry = null;

	private M scoreManager = null;


	public NodeIdentifierManager(JType componentType, String name, BiMap<String, Node> entityRegistry, M scoreManager){
		super(componentType, name);

		setEntityRegistry(entityRegistry);
		setScoreManager(scoreManager);
	}

	@Override
	public Node prepare(Node node){
		M scoreManager = getScoreManager();

		E score = scoreManager.prepare(node);
		if(score == null){
			return null;
		}

		return node;
	}

	@Override
	public JExpression createExpression(Node node){
		String entityId = getEntityId(node);

		return JExpr.lit(entityId);
	}

	public String getEntityId(Node node){
		BiMap<String, Node> entityRegistry = getEntityRegistry();

		BiMap<Node, String> entityIds = entityRegistry.inverse();

		String result = entityIds.get(node);
		if(result == null){
			throw new IllegalArgumentException();
		}

		return result;
	}

	public String[] getValues(){
		List<Node> elements = getElements();

		String[] result = elements.stream()
			.map(element -> getEntityId(element))
			.toArray(String[]::new);

		return result;
	}

	public Integer[] getScoreIndices(){
		M scoreManager = getScoreManager();

		List<Node> elements = getElements();

		Integer[] result = new Integer[elements.size()];

		for(int i = 0; i < elements.size(); i++){
			Node element = elements.get(i);

			E score = scoreManager.prepare(element);

			result[i] = scoreManager.getOrInsert(score);
		}

		return result;
	}

	public BiMap<String, Node> getEntityRegistry(){
		return this.entityRegistry;
	}

	private void setEntityRegistry(BiMap<String, Node> entityRegistry){
		this.entityRegistry = Objects.requireNonNull(entityRegistry);
	}

	public M getScoreManager(){
		return this.scoreManager;
	}

	private void setScoreManager(M scoreManager){
		this.scoreManager = Objects.requireNonNull(scoreManager);
	}
}
