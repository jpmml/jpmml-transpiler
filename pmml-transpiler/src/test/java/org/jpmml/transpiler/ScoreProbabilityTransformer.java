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

import java.util.HashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;

import org.dmg.pmml.ComplexScoreDistribution;
import org.dmg.pmml.PMML;
import org.dmg.pmml.ScoreDistribution;
import org.dmg.pmml.Visitor;
import org.dmg.pmml.VisitorAction;
import org.dmg.pmml.tree.Node;
import org.jpmml.evaluator.PMMLTransformer;
import org.jpmml.model.visitors.AbstractVisitor;

// XXX
public class ScoreProbabilityTransformer implements PMMLTransformer<RuntimeException> {

	@Override
	public PMML apply(PMML pmml){
		Visitor visitor = new AbstractVisitor(){

			@Override
			public VisitorAction visit(Node node){

				if(node.hasScoreDistributions()){
					List<ScoreDistribution> scoreDistributions = node.getScoreDistributions();

					Map<String, Double> sums = new HashMap<>();

					for(ScoreDistribution scoreDistribution : scoreDistributions){
						String targetField = scoreDistribution.getTargetField();
						Number recordCount = scoreDistribution.requireRecordCount();

						sums.merge(targetField, recordCount.doubleValue(), Double::sum);
					}

					for(ListIterator<ScoreDistribution> it = scoreDistributions.listIterator(); it.hasNext(); ){
						ScoreDistribution scoreDistribution = it.next();

						String targetField = scoreDistribution.getTargetField();
						Number recordCount = scoreDistribution.requireRecordCount();

						Double sum = sums.get(targetField);

						ScoreDistribution probabilityScoreDistribution = new ComplexScoreDistribution(scoreDistribution)
							.setRecordCount(null)
							.setProbability(recordCount.doubleValue() / sum);

						it.set(probabilityScoreDistribution);
					}
				}

				return super.visit(node);
			}
		};

		visitor.applyTo(pmml);

		return pmml;
	}
}
