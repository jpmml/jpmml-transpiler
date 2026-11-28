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
package org.jpmml.transpiler.testing;

import org.jpmml.evaluator.testing.FloatEquivalence;
import org.jpmml.evaluator.testing.PMMLEquivalence;
import org.jpmml.translator.JResourceInitializerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ResourceThresholdTest extends TranspilerBatchTest implements Algorithms, Datasets {

	public ResourceThresholdTest(){
		super(new PMMLEquivalence(1e-13, 1e-13));
	}

	@BeforeEach
	public void setUp(){
		JResourceInitializerFactory.setThreshold(1);
	}

	@AfterEach
	public void tearDown(){
		JResourceInitializerFactory.setThreshold(null);
	}

	@Test
	public void evaluateDecisionTreeAudit() throws Exception {
		evaluate(DECISION_TREE, AUDIT);
	}

	@Test
	public void evaluateMultiDecisionTreeAudit() throws Exception {
		evaluate("MultiDecisionTree", AUDIT);
	}

	@Test
	public void evaluateMultiRandomForestAudit() throws Exception {
		evaluate("MultiRandomForest", AUDIT);
	}

	@Test
	public void evaluateRandomForestAudit() throws Exception {
		evaluate(RANDOM_FOREST, AUDIT);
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
	public void evaluateMultiDecisionTreeAuto() throws Exception {
		evaluate("MultiDecisionTree", AUTO);
	}

	@Test
	public void evaluateMultiVectorLeafXGBoostAuto() throws Exception {
		JResourceInitializerFactory.setThreshold(0);

		evaluate("MultiVectorLeafXGBoost", AUTO, new FloatEquivalence(0));
	}

	@Test
	public void evaluateVotingEnsembleAuto() throws Exception {
		evaluate(VOTING_ENSEMBLE, AUTO);
	}

	@Test
	public void evaluateGradientBoostingIris() throws Exception {
		JResourceInitializerFactory.setThreshold(64);

		evaluate(GRADIENT_BOOSTING, IRIS);
	}
}