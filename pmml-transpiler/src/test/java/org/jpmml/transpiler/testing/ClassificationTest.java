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
package org.jpmml.transpiler.testing;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.google.common.base.Equivalence;
import org.jpmml.evaluator.PMMLTransformer;
import org.jpmml.evaluator.ResultField;
import org.jpmml.evaluator.testing.FloatEquivalence;
import org.jpmml.evaluator.testing.PMMLEquivalence;
import org.jpmml.transpiler.ScoreProbabilityTransformer;
import org.junit.jupiter.api.Test;

public class ClassificationTest extends TranspilerBatchTest implements Algorithms, Datasets {

	public ClassificationTest(){
		super(new PMMLEquivalence(1e-13, 1e-13));
	}

	@Override
	public TranspilerBatch createBatch(String algorithm, String dataset, Predicate<ResultField> columnFilter, Equivalence<Object> equivalence){
		TranspilerBatch result = new TranspilerBatch(algorithm, dataset, columnFilter, equivalence){

			@Override
			public ClassificationTest getArchiveBatchTest(){
				return ClassificationTest.this;
			}

			@Override
			public String getInputCsvPath(){
				String path = super.getInputCsvPath();

				path = path.replace("Cat", "");

				return path;
			}

			@Override
			public String getOutputCsvPath(){
				String path = super.getOutputCsvPath();

				path = path.replace("Probabilistic", "");

				return path;
			}

			@Override
			public String getPmmlPath(){
				String path = super.getPmmlPath();

				path = path.replace("Probabilistic", "");

				return path;
			}

			@Override
			protected List<PMMLTransformer<?>> getTransformers(){
				String algorithm = getAlgorithm();

				List<PMMLTransformer<?>> transformers = super.getTransformers();

				if(algorithm.startsWith("Probabilistic")){
					List<PMMLTransformer<?>> result = new ArrayList<>();
					result.add(new ScoreProbabilityTransformer());
					result.addAll(transformers);

					return result;
				}

				return transformers;
			}
		};

		return result;
	}

	@Test
	public void evaluateAdaBoostAudit() throws Exception {
		evaluate(ADA_BOOST, AUDIT);
	}

	@Test
	public void evaluateDecisionTreeAudit() throws Exception {
		evaluate(DECISION_TREE, AUDIT);
	}

	@Test
	public void evaluateDecisionTreeAuditCat() throws Exception {
		evaluate(DECISION_TREE, AUDIT + "Cat");
	}

	@Test
	public void evaluateDecisionTreeAuditNA() throws Exception {
		evaluate(DECISION_TREE, AUDIT_NA);
	}

	@Test
	public void evaluateDecisionTreeAuditCatNA() throws Exception {
		evaluate(DECISION_TREE, AUDIT + "CatNA");
	}

	@Test
	public void evaluateGradientBoostingAudit() throws Exception {
		evaluate(GRADIENT_BOOSTING, AUDIT);
	}

	@Test
	public void evaluateHistGradientBoostingAudit() throws Exception {
		evaluate(HIST_GRADIENT_BOOSTING, AUDIT);
	}

	@Test
	public void evaluateLightGBMAudit() throws Exception {
		evaluate(LIGHT_GBM, AUDIT);
	}

	@Test
	public void evaluateLightGBMAuditNA() throws Exception {
		evaluate(LIGHT_GBM, AUDIT_NA);
	}

	@Test
	public void evaluateLogisticRegressionAudit() throws Exception {
		evaluate(LOGISTIC_REGRESSION, AUDIT);
	}

	@Test
	public void evaluateMultiDecisionTreeAudit() throws Exception {
		evaluate("MultiDecisionTree", AUDIT);
	}

	@Test
	public void evaluateMultiDecisionTreeAuditNA() throws Exception {
		evaluate("MultiDecisionTree", AUDIT_NA);
	}

	@Test
	public void evaluateMultiRandomForestAudit() throws Exception {
		evaluate("MultiRandomForest", AUDIT);
	}

	@Test
	public void evaluateProbabilisticMultiRandomForestAudit() throws Exception {
		evaluate("ProbabilisticMultiRandomForest", AUDIT);
	}

	@Test
	public void evaluateMultiRandomForestAuditNA() throws Exception {
		evaluate("MultiRandomForest", AUDIT_NA);
	}

	@Test
	public void evaluateMultiScalarLeafXGBoostAudit() throws Exception {
		evaluate("MultiScalarLeafXGBoost", AUDIT, excludeFields("probability(Gender, 0)", "probability(Adjusted, 0)"), new FloatEquivalence(9));
	}

	@Test
	public void evaluateMultiScalarLeafXGBoostAuditNA() throws Exception {
		evaluate("MultiScalarLeafXGBoost", AUDIT_NA, excludeFields("probability(Gender, 0)", "probability(Adjusted, 0)"), new FloatEquivalence(10));
	}

	@Test
	public void evaluateMultiVectorLeafXGBoostAudit() throws Exception {
		evaluate("MultiVectorLeafXGBoost", AUDIT, excludeFields("probability(Gender, 0)", "probability(Adjusted, 0)"), new FloatEquivalence(8));
	}

	@Test
	public void evaluateMultiVectorLeafXGBoostAuditNA() throws Exception {
		evaluate("MultiVectorLeafXGBoost", AUDIT_NA, excludeFields("probability(Gender, 0)", "probability(Adjusted, 0)"), new FloatEquivalence(8));
	}

	@Test
	public void evaluateRandomForestAudit() throws Exception {
		evaluate(RANDOM_FOREST, AUDIT);
	}

	@Test
	public void evaluateRandomForestAuditCat() throws Exception {
		evaluate(RANDOM_FOREST, AUDIT + "Cat");
	}

	@Test
	public void evaluateProbabilisticRandomForestAudit() throws Exception {
		evaluate("ProbabilisticRandomForest", AUDIT);
	}

	@Test
	public void evaluateRandomForestAuditNA() throws Exception {
		evaluate(RANDOM_FOREST, AUDIT_NA);
	}

	@Test
	public void evaluateRandomForestAuditCatNA() throws Exception {
		evaluate(RANDOM_FOREST, AUDIT + "CatNA");
	}

	@Test
	public void evaluateSelectFirstAudit() throws Exception {
		evaluate("SelectFirst", AUDIT);
	}

	@Test
	public void evaluateVotingRandomForestAudit() throws Exception {
		evaluate(VOTING_RANDOM_FOREST, AUDIT);
	}

	@Test
	public void evaluateWeightedVotingRandomForestAudit() throws Exception {
		evaluate(WEIGHTED_VOTING_RANDOM_FOREST, AUDIT);
	}

	@Test
	public void evaluateXGBoostAudit() throws Exception {
		evaluate(XGBOOST, AUDIT, excludeFields(AUDIT_PROBABILITY_FALSE), new FloatEquivalence(9));
	}

	@Test
	public void evaluateXGBoostAuditNA() throws Exception {
		evaluate(XGBOOST, AUDIT_NA, excludeFields(AUDIT_PROBABILITY_FALSE), new FloatEquivalence(9));
	}

	@Test
	public void evaluateLinearDiscriminantAnalysisSentiment() throws Exception {
		evaluate(LINEAR_DISCRIMINANT_ANALYSIS, SENTIMENT, new PMMLEquivalence(3e-13, 3e-13));
	}

	@Test
	public void evaluateLinearSVCSentiment() throws Exception {
		evaluate(LINEAR_SVC, SENTIMENT);
	}

	@Test
	public void evaluateLogisticRegressionSentiment() throws Exception {
		evaluate(LOGISTIC_REGRESSION, SENTIMENT);
	}

	@Test
	public void evaluateRandomForestSentiment() throws Exception {
		evaluate(RANDOM_FOREST, SENTIMENT);
	}

	@Test
	public void evaluateXGBoostSentiment() throws Exception {
		evaluate(XGBOOST, SENTIMENT, excludeFields(SENTIMENT_PROBABILITY_FALSE), new FloatEquivalence(11));
	}

	@Test
	public void evaluateDecisionTreeIris() throws Exception {
		evaluate(DECISION_TREE, IRIS);
	}

	@Test
	public void evaluateGradientBoostingIris() throws Exception {
		evaluate(GRADIENT_BOOSTING, IRIS);
	}

	@Test
	public void evaluateHistGradientBoostingIris() throws Exception {
		evaluate(HIST_GRADIENT_BOOSTING, IRIS);
	}

	@Test
	public void evaluateHistGradientBoostingIrisCat() throws Exception {
		evaluate(HIST_GRADIENT_BOOSTING, IRIS + "Cat");
	}

	@Test
	public void evaluateLightGBMIris() throws Exception {
		evaluate(LIGHT_GBM, IRIS);
	}

	@Test
	public void evaluateLogisticRegressionIris() throws Exception {
		evaluate(LOGISTIC_REGRESSION, IRIS);
	}

	@Test
	public void evaluateRandomForestIris() throws Exception {
		evaluate(RANDOM_FOREST, IRIS);
	}

	@Test
	public void evaluateProbabilisticRandomForestIris() throws Exception {
		evaluate("ProbabilisticRandomForest", IRIS);
	}

	@Test
	public void evaluateVotingRandomForestIris() throws Exception {
		evaluate(VOTING_RANDOM_FOREST, IRIS);
	}

	@Test
	public void evaluateWeightedVotingRandomForestIris() throws Exception {
		evaluate(WEIGHTED_VOTING_RANDOM_FOREST, IRIS);
	}

	@Test
	public void evaluateXGBoostIris() throws Exception {
		evaluate(XGBOOST, IRIS, new FloatEquivalence(7));
	}
}