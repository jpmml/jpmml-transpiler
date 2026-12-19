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
package org.jpmml.translator.regression;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.common.collect.Iterables;
import com.sun.codemodel.JMethod;
import org.dmg.pmml.MiningFunction;
import org.dmg.pmml.PMML;
import org.dmg.pmml.regression.RegressionModel;
import org.dmg.pmml.regression.RegressionTable;
import org.jpmml.evaluator.TargetField;
import org.jpmml.model.UnsupportedAttributeException;
import org.jpmml.model.UnsupportedElementException;
import org.jpmml.translator.FieldInfoMap;
import org.jpmml.translator.TranslationContext;

public class MultipleTargetRegressionModelTranslator extends RegressionModelTranslator {

	public MultipleTargetRegressionModelTranslator(PMML pmml, RegressionModel regressionModel){
		super(pmml, regressionModel);

		if(hasSoleTargetField()){
			throw new UnsupportedElementException(regressionModel);
		}
	}

	@Override
	public void createEvaluateMethod(TranslationContext context){
		RegressionModel regressionModel = getModel();

		MiningFunction miningFunction = regressionModel.requireMiningFunction();
		switch(miningFunction){
			case REGRESSION:
				{
					Map<TargetField, JMethod> regressorMethods = translateRegressor(context);

					createEvaluateMultiRegressionMethod(regressorMethods, context);
				}
				break;
			case CLASSIFICATION:
				{
					Map<TargetField, JMethod> classifierMethods = translateClassifier(context);

					createEvaluateMultiClassificationMethod(classifierMethods, context);
				}
				break;
			default:
				throw new UnsupportedAttributeException(regressionModel, miningFunction);
		}
	}

	@Override
	public Map<TargetField, JMethod> translateRegressor(TranslationContext context){
		RegressionModel regressionModel = getModel();

		List<RegressionTable> regressionTables = regressionModel.getRegressionTables();

		FieldInfoMap fieldInfos = getFieldInfos(new HashSet<>(regressionTables), context);

		Map<TargetField, JMethod> result = new LinkedHashMap<>();

		List<TargetField> targetFields = getMultipleTargetFields();
		for(TargetField targetField : targetFields){
			List<RegressionTable> targetRegressionTables = getRegressionTables(regressionTables, targetField);

			RegressionTable regressionTable = Iterables.getOnlyElement(targetRegressionTables);

			JMethod evaluateMethod = translateRegressor(regressionTable, fieldInfos, context);

			result.put(targetField, evaluateMethod);
		}

		return result;
	}

	@Override
	public Map<TargetField, JMethod> translateClassifier(TranslationContext context){
		RegressionModel regressionModel = getModel();

		List<RegressionTable> regressionTables = regressionModel.getRegressionTables();

		FieldInfoMap fieldInfos = getFieldInfos(new HashSet<>(regressionTables), context);

		Map<TargetField, JMethod> result = new LinkedHashMap<>();

		List<TargetField> targetFields = getMultipleTargetFields();
		for(TargetField targetField : targetFields){
			List<RegressionTable> targetRegressionTables = getRegressionTables(regressionTables, targetField);

			JMethod evaluateListMethod = translateClassifier(targetRegressionTables, fieldInfos, context);

			result.put(targetField, evaluateListMethod);
		}

		return result;
	}

	static
	private List<RegressionTable> getRegressionTables(List<RegressionTable> regressionTables, TargetField targetField){
		String name = targetField.getName();

		List<RegressionTable> result = new ArrayList<>();

		for(RegressionTable regressionTable : regressionTables){

			if(Objects.equals(regressionTable.getTargetField(), name)){
				result.add(regressionTable);
			}
		}

		if(result.isEmpty()){
			throw new IllegalArgumentException();
		}

		return result;
	}
}