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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.sun.codemodel.JExpr;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JMethod;
import com.sun.codemodel.JVar;
import org.dmg.pmml.MiningFunction;
import org.dmg.pmml.PMML;
import org.dmg.pmml.tree.Node;
import org.dmg.pmml.tree.TreeModel;
import org.jpmml.evaluator.TargetField;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.model.UnsupportedAttributeException;
import org.jpmml.model.UnsupportedElementException;
import org.jpmml.translator.IdentifierUtil;
import org.jpmml.translator.MethodScope;
import org.jpmml.translator.ModelTranslator;
import org.jpmml.translator.TranslationContext;

public class MultipleTargetTreeModelTranslator extends TreeModelTranslator {

	public MultipleTargetTreeModelTranslator(PMML pmml, TreeModel treeModel){
		super(pmml, treeModel);

		if(hasSoleTargetField()){
			throw new UnsupportedElementException(treeModel);
		}

		NodeType nodeType = getNodeType();

		MiningFunction miningFunction = treeModel.requireMiningFunction();
		switch(miningFunction){
			case REGRESSION:
				break;
			case CLASSIFICATION:
				switch(nodeType){
					case SCORE:
						throw new UnsupportedElementException(treeModel);
					case SCORE_DISTRIBUTION:
						break;
					default:
						throw new IllegalArgumentException();
				}
				break;
			default:
				throw new UnsupportedAttributeException(treeModel, miningFunction);
		}
	}

	@Override
	public void createEvaluateMethod(TranslationContext context){
		TreeModel treeModel = getModel();

		List<TargetField> targetFields = getMultipleTargetFields();

		MiningFunction miningFunction = treeModel.requireMiningFunction();
		switch(miningFunction){
			case REGRESSION:
				{
					JMethod regressorMethod = translateRegressor(context);

					createEvaluateMultiRegressionMethod(regressorMethod, targetFields, context);
				}
				break;
			case CLASSIFICATION:
				{
					JMethod classifierMethod = translateClassifier(context);

					createEvaluateMultiClassificationMethod(classifierMethod, targetFields, context);
				}
				break;
			default:
				throw new UnsupportedAttributeException(treeModel, miningFunction);
		}
	}

	@Override
	public JMethod translateRegressor(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		List<String> targetFieldNames = getMultipleTargetFields().stream()
			.map(TargetField::getName)
			.collect(Collectors.toList());

		NodeMultiScoreManager multiScoreManager = new NodeMultiScoreManager(context.ref(Number[].class), IdentifierUtil.create("scores", node), targetFieldNames);

		JMethod evaluateNodeMethod = createEvaluateNodeMethod(multiScoreManager, context);

		JFieldVar scoresVar = initScoresVar(multiScoreManager, targetFieldNames.size(), context);

		JMethod evaluateTreeModelMethod = createEvaluatorMethod(Number[].class, treeModel, false, context);

		try {
			context.pushScope(new MethodScope(evaluateTreeModelMethod));

			JVar indexVar = context.declare(int.class, "index", createEvaluatorMethodInvocation(evaluateNodeMethod, context));

			context._returnIf(indexVar.eq(NodeMultiScoreManager.RESULT_MISSING), JExpr._null());

			context._return(scoresVar.component(indexVar));
		} finally {
			context.popScope();
		}

		return evaluateTreeModelMethod;
	}

	@Override
	public JMethod translateClassifier(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		Map<String, List<?>> targetCategories = new LinkedHashMap<>();

		List<TargetField> targetFields = getMultipleTargetFields();
		for(TargetField targetField : targetFields){
			List<?> categories = targetField.getCategories();

			targetCategories.put(targetField.getName(), categories);
		}

		ValueFactory<Number> valueFactory = ModelTranslator.getValueFactory(treeModel);

		NodeMultiScoreDistributionManager<?> multiScoreDistributionManager = new NodeMultiScoreDistributionManager<>(valueFactory, context.ref(Number[].class), IdentifierUtil.create("scores", node), targetCategories);

		JMethod evaluateNodeMethod = createEvaluateNodeMethod(multiScoreDistributionManager, context);

		int length = 0;

		for(List<?> categories : targetCategories.values()){
			length += categories.size();
		}

		JFieldVar scoresVar = initScoresVar(multiScoreDistributionManager, length, context);

		JMethod evaluateTreeModelMethod = createEvaluatorMethod(Number[].class, treeModel, false, context);

		try {
			context.pushScope(new MethodScope(evaluateTreeModelMethod));

			JVar indexVar = context.declare(int.class, "index", createEvaluatorMethodInvocation(evaluateNodeMethod, context));

			context._returnIf(indexVar.eq(NodeMultiScoreDistributionManager.RESULT_MISSING), JExpr._null());

			context._return(scoresVar.component(indexVar));
		} finally {
			context.popScope();
		}

		return evaluateTreeModelMethod;
	}
}