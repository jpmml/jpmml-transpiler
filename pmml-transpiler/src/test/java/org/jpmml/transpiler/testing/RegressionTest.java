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

import java.util.function.Predicate;

import com.google.common.base.Equivalence;
import org.jpmml.evaluator.ResultField;
import org.jpmml.evaluator.testing.FloatEquivalence;
import org.jpmml.evaluator.testing.PMMLEquivalence;
import org.junit.jupiter.api.Test;

public class RegressionTest extends TranspilerBatchTest implements Algorithms, Datasets {

	public RegressionTest(){
		super(new PMMLEquivalence(1e-13, 1e-13));
	}

	@Override
	public TranspilerBatch createBatch(String algorithm, String dataset, Predicate<ResultField> columnFilter, Equivalence<Object> equivalence){
		TranspilerBatch result = new TranspilerBatch(algorithm, dataset, columnFilter, equivalence){

			@Override
			public RegressionTest getArchiveBatchTest(){
				return RegressionTest.this;
			}

			@Override
			public String getInputCsvPath(){
				String path = super.getInputCsvPath();

				path = path.replace("Cat", "");

				return path;
			}
		};

		return result;
	}

	@Test
	public void evaluateAdaBoostAuto() throws Exception {
		evaluate(ADA_BOOST, AUTO);
	}

	@Test
	public void evaluateDecisionTreeAuto() throws Exception {
		evaluate(DECISION_TREE, AUTO);
	}

	@Test
	public void evaluateDecisionTreeAutoCat() throws Exception {
		evaluate(DECISION_TREE, AUTO + "Cat");
	}

	@Test
	public void evaluateDecisionTreeAutoNA() throws Exception {
		evaluate(DECISION_TREE, AUTO_NA);
	}

	@Test
	public void evaluateDecisionTreeAutoCatNA() throws Exception {
		evaluate(DECISION_TREE, AUTO + "CatNA");
	}

	@Test
	public void evaluateGradientBoostingAuto() throws Exception {
		evaluate(GRADIENT_BOOSTING, AUTO);
	}

	@Test
	public void evaluateHistGradientBoostingAuto() throws Exception {
		evaluate(HIST_GRADIENT_BOOSTING, AUTO);
	}

	@Test
	public void evaluateIsotonicRegressionAuto() throws Exception {
		evaluate("IsotonicRegression", AUTO);
	}

	@Test
	public void evaluateLightGBMAuto() throws Exception {
		evaluate(LIGHT_GBM, AUTO);
	}

	@Test
	public void evaluateLightGBMAutoNA() throws Exception {
		evaluate(LIGHT_GBM, AUTO_NA);
	}

	@Test
	public void evaluateLinearRegressionAuto() throws Exception {
		evaluate(LINEAR_REGRESSION, AUTO);
	}

	@Test
	public void evaluateLinearRegressionAutoNA() throws Exception {
		evaluate(LINEAR_REGRESSION, AUTO_NA);
	}

	@Test
	public void evaluateMultiDecisionTreeAuto() throws Exception {
		evaluate("MultiDecisionTree", AUTO);
	}

	@Test
	public void evaluateMultiDecisionTreeAutoNA() throws Exception {
		evaluate("MultiDecisionTree", AUTO_NA);
	}

	@Test
	public void evaluateMultiLinearRegressionAuto() throws Exception {
		evaluate("MultiLinearRegression", AUTO);
	}

	@Test
	public void evaluateMultiRandomForestAuto() throws Exception {
		evaluate("MultiRandomForest", AUTO);
	}

	@Test
	public void evaluateMultiRandomForestAutoNA() throws Exception {
		evaluate("MultiRandomForest", AUTO_NA);
	}

	@Test
	public void evaluateMultiScalarLeafXGBoostAuto() throws Exception {
		evaluate("MultiScalarLeafXGBoost", AUTO, new FloatEquivalence(0));
	}

	@Test
	public void evaluateMultiScalarLeafXGBoostAutoNA() throws Exception {
		evaluate("MultiScalarLeafXGBoost", AUTO_NA, new FloatEquivalence(0));
	}

	@Test
	public void evaluateMultiVectorLeafXGBoostAuto() throws Exception {
		evaluate("MultiVectorLeafXGBoost", AUTO, new FloatEquivalence(0));
	}

	@Test
	public void evaluateMultiVectorLeafXGBoostAutoNA() throws Exception {
		evaluate("MultiVectorLeafXGBoost", AUTO_NA, new FloatEquivalence(0));
	}

	@Test
	public void evaluateRandomForestAuto() throws Exception {
		evaluate(RANDOM_FOREST, AUTO);
	}

	@Test
	public void evaluateRandomForestAutoCat() throws Exception {
		evaluate(RANDOM_FOREST, AUTO + "Cat");
	}

	@Test
	public void evaluateRandomForestAutoNA() throws Exception {
		evaluate(RANDOM_FOREST, AUTO_NA);
	}

	@Test
	public void evaluateRandomForestAutoCatNA() throws Exception {
		evaluate(RANDOM_FOREST, AUTO + "CatNA");
	}

	@Test
	public void evaluateSelectFirstAuto() throws Exception {
		evaluate("SelectFirst", AUTO);
	}

	@Test
	public void evaluateVotingEnsembleAuto() throws Exception {
		evaluate(VOTING_ENSEMBLE, AUTO);
	}

	@Test
	public void evaluateXGBoostAuto() throws Exception {
		evaluate(XGBOOST, AUTO, new FloatEquivalence(0));
	}

	@Test
	public void evaluateXGBoostAutoNA() throws Exception {
		evaluate(XGBOOST, AUTO_NA, new FloatEquivalence(0));
	}
}