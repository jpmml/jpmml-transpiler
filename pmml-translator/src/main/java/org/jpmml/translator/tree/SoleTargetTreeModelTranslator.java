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

import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JInvocation;
import com.sun.codemodel.JMethod;
import com.sun.codemodel.JVar;
import org.dmg.pmml.PMML;
import org.dmg.pmml.tree.Node;
import org.dmg.pmml.tree.TreeModel;
import org.jpmml.evaluator.Classification;
import org.jpmml.evaluator.ProbabilityDistribution;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.Vote;
import org.jpmml.model.UnsupportedElementException;
import org.jpmml.translator.IdentifierUtil;
import org.jpmml.translator.MethodScope;
import org.jpmml.translator.ModelTranslator;
import org.jpmml.translator.TranslationContext;

public class SoleTargetTreeModelTranslator extends TreeModelTranslator {

	public SoleTargetTreeModelTranslator(PMML pmml, TreeModel treeModel){
		super(pmml, treeModel);

		if(!hasSoleTargetField()){
			throw new UnsupportedElementException(treeModel);
		}
	}

	@Override
	public JMethod translateRegressor(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		NodeScoreManager scoreManager = new NodeScoreManager(context.ref(Number.class), IdentifierUtil.create("scores", node));

		JMethod evaluateNodeMethod = createEvaluateNodeMethod(scoreManager, context);

		JFieldVar scoresVar = initScoresVar(scoreManager, context);

		JMethod evaluateTreeModelMethod = createEvaluatorMethod(Number.class, treeModel, false, context);

		try {
			context.pushScope(new MethodScope(evaluateTreeModelMethod));

			JVar indexVar = context.declare(int.class, "index", createEvaluatorMethodInvocation(evaluateNodeMethod, context));

			context._returnIf(indexVar.eq(NodeScoreManager.RESULT_MISSING), JExpr._null());

			context._return(scoresVar.component(indexVar));
		} finally {
			context.popScope();
		}

		return evaluateTreeModelMethod;
	}

	@Override
	public JMethod translateClassifier(TranslationContext context){
		NodeType nodeType = getNodeType();

		switch(nodeType){
			case SCORE:
				return translateScoreClassifier(context);
			case SCORE_DISTRIBUTION:
				return translateScoreDistributionClassifier(context);
			default:
				throw new IllegalArgumentException();
		}
	}

	private JMethod translateScoreClassifier(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		NodeVoteManager voteManager = new NodeVoteManager(context, context.ref(Object.class), IdentifierUtil.create("scores", node));

		JMethod evaluateNodeMethod = createEvaluateNodeMethod(voteManager, context);

		JDefinedClass owner = context.getOwner();

		voteManager.initArrayVar(owner);
		voteManager.initArray();

		JFieldVar scoresVar = voteManager.getArrayVar();

		JMethod createVoteMethod = ModelTranslator.ensureCreateVoteMethod(context);

		JMethod evaluateTreeModelMethod = createEvaluatorMethod(Vote.class, treeModel, false, context);

		try {
			context.pushScope(new MethodScope(evaluateTreeModelMethod));

			JVar indexVar = context.declare(int.class, "index", createEvaluatorMethodInvocation(evaluateNodeMethod, context));

			context._returnIf(indexVar.eq(NodeVoteManager.RESULT_MISSING), JExpr._null());

			context._return(JExpr.invoke(createVoteMethod).arg(scoresVar.component(indexVar)));
		} finally {
			context.popScope();
		}

		return evaluateTreeModelMethod;
	}

	private JMethod translateScoreDistributionClassifier(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		List<?> categories = getTargetCategories();

		ValueFactory<Number> valueFactory = ModelTranslator.getValueFactory(treeModel);

		NodeScoreDistributionManager<?> scoreDistributionManager = new NodeScoreDistributionManager<>(valueFactory, context.ref(Number[].class), IdentifierUtil.create("scores", node), categories);

		JMethod evaluateNodeMethod = createEvaluateNodeMethod(scoreDistributionManager, context);

		JFieldVar scoresVar = initScoresVar(scoreDistributionManager, categories.size(), context);

		JMethod evaluateTreeModelMethod = createEvaluatorMethod(Classification.class, treeModel, true, context);

		try {
			context.pushScope(new MethodScope(evaluateTreeModelMethod));

			JVar indexVar = context.declare(int.class, "index", createEvaluatorMethodInvocation(evaluateNodeMethod, context));

			context._returnIf(indexVar.eq(NodeScoreDistributionManager.RESULT_MISSING), JExpr._null());

			JVar scoreVar = context.declare(Number[].class, "score", scoresVar.component(indexVar));

			JInvocation valuesInvocation = createValueMapInvocation(categories, scoreVar, 0, context);

			context._return(context._new(ProbabilityDistribution.class, valuesInvocation));
		} finally {
			context.popScope();
		}

		return evaluateTreeModelMethod;
	}
}