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
package org.jpmml.translator;

import java.util.LinkedHashSet;
import java.util.Set;

import org.dmg.pmml.ScoreDistribution;
import org.dmg.pmml.VisitorAction;
import org.dmg.pmml.regression.RegressionTable;
import org.dmg.pmml.tree.Node;
import org.jpmml.model.visitors.AbstractVisitor;

public class TargetCategoryFinder extends AbstractVisitor {

	private Set<Object> targetCategories = new LinkedHashSet<>();


	@Override
	public VisitorAction visit(ScoreDistribution scoreDistribution){
		Object value = scoreDistribution.requireValue();

		addTargetCategory(value);

		return super.visit(scoreDistribution);
	}

	@Override
	public VisitorAction visit(Node node){

		if(!node.hasNodes()){

			if(!node.hasScoreDistributions()){
				Object score = node.getScore();

				if(score != null){
					addTargetCategory(score);
				}
			}
		}

		return super.visit(node);
	}

	@Override
	public VisitorAction visit(RegressionTable regressionTable){
		Object targetCategory = regressionTable.requireTargetCategory();

		addTargetCategory(targetCategory);

		return super.visit(regressionTable);
	}

	public void addTargetCategory(Object targetCategory){
		Set<Object> targetCategories = getTargetCategories();

		targetCategories.add(targetCategory);
	}

	public Set<Object> getTargetCategories(){
		return this.targetCategories;
	}
}