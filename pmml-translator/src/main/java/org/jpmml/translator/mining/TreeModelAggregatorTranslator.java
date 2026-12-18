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
package org.jpmml.translator.mining;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.common.collect.Iterables;
import com.sun.codemodel.JArray;
import com.sun.codemodel.JBlock;
import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JForLoop;
import com.sun.codemodel.JInvocation;
import com.sun.codemodel.JMethod;
import com.sun.codemodel.JVar;
import org.dmg.pmml.MathContext;
import org.dmg.pmml.MiningFunction;
import org.dmg.pmml.PMML;
import org.dmg.pmml.PMMLObject;
import org.dmg.pmml.Target;
import org.dmg.pmml.True;
import org.dmg.pmml.mining.MiningModel;
import org.dmg.pmml.mining.Segment;
import org.dmg.pmml.mining.Segmentation;
import org.dmg.pmml.tree.Node;
import org.dmg.pmml.tree.TreeModel;
import org.jpmml.evaluator.Classification;
import org.jpmml.evaluator.ProbabilityAggregator;
import org.jpmml.evaluator.ProbabilityDistribution;
import org.jpmml.evaluator.TargetField;
import org.jpmml.evaluator.TypeUtil;
import org.jpmml.evaluator.Value;
import org.jpmml.evaluator.ValueAggregator;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.ValueUtil;
import org.jpmml.evaluator.VoteAggregator;
import org.jpmml.model.UnsupportedAttributeException;
import org.jpmml.model.UnsupportedElementException;
import org.jpmml.translator.AggregatorBuilder;
import org.jpmml.translator.ArrayInfoMap;
import org.jpmml.translator.EvaluationContextRef;
import org.jpmml.translator.FieldInfoMap;
import org.jpmml.translator.IdentifierUtil;
import org.jpmml.translator.JClassInitializer;
import org.jpmml.translator.JDirectInitializer;
import org.jpmml.translator.JResourceInitializerFactory;
import org.jpmml.translator.MethodScope;
import org.jpmml.translator.ModelTranslator;
import org.jpmml.translator.Modifiers;
import org.jpmml.translator.PMMLObjectUtil;
import org.jpmml.translator.Scope;
import org.jpmml.translator.TranslationContext;
import org.jpmml.translator.ValueFactoryRef;
import org.jpmml.translator.tree.NodeMultiScoreDistributionManager;
import org.jpmml.translator.tree.NodeMultiScoreManager;
import org.jpmml.translator.tree.NodeScoreDistributionManager;
import org.jpmml.translator.tree.NodeScoreManager;
import org.jpmml.translator.tree.NodeVoteManager;
import org.jpmml.translator.tree.Scorer;
import org.jpmml.translator.tree.TreeModelTranslator;

public class TreeModelAggregatorTranslator extends MiningModelTranslator {

	public TreeModelAggregatorTranslator(PMML pmml, MiningModel miningModel){
		super(pmml, miningModel);

		MiningFunction miningFunction = miningModel.requireMiningFunction();
		switch(miningFunction){
			case REGRESSION:
			case CLASSIFICATION:
				break;
			default:
				throw new UnsupportedAttributeException(miningModel, miningFunction);
		}

		MathContext mathContext = miningModel.getMathContext();

		Segmentation segmentation = miningModel.requireSegmentation();

		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		switch(multipleModelMethod){
			case SUM:
			case WEIGHTED_SUM:
			case AVERAGE:
			case WEIGHTED_AVERAGE:
			case MEDIAN:
			case WEIGHTED_MEDIAN:
				break;
			case MAJORITY_VOTE:
			case WEIGHTED_MAJORITY_VOTE:
				{
					if(!hasSoleTargetField()){
						throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
					}
				}
				break;
			default:
				throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
		}

		Segmentation.MissingPredictionTreatment missingPredictionTreatment = segmentation.getMissingPredictionTreatment();
		switch(missingPredictionTreatment){
			case RETURN_MISSING:
				break;
			case CONTINUE:
				switch(multipleModelMethod){
					case MAJORITY_VOTE:
					case WEIGHTED_MAJORITY_VOTE:
						throw new UnsupportedAttributeException(segmentation, missingPredictionTreatment);
					default:
						break;
				}
				break;
			default:
				throw new UnsupportedAttributeException(segmentation, missingPredictionTreatment);
		}

		List<Segment> segments = segmentation.requireSegments();
		for(Segment segment : segments){
			@SuppressWarnings("unused")
			True _true = segment.requirePredicate(True.class);
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			checkMathContext(treeModel, mathContext);
			checkMiningSchema(treeModel);
			checkTargets(treeModel);
			checkOutput(treeModel);

			@SuppressWarnings("unused")
			ModelTranslator<?> modelTranslator = newModelTranslator(treeModel);

			TreeModelTranslator.NodeType nodeType = TreeModelTranslator.inferNodeType(treeModel);

			switch(miningFunction){
				case REGRESSION:
					switch(nodeType){
						case SCORE:
							break;
						case SCORE_DISTRIBUTION:
							throw new UnsupportedElementException(treeModel);
						default:
							throw new IllegalArgumentException();
					}
					break;
				case CLASSIFICATION:
					switch(multipleModelMethod){
						case MAJORITY_VOTE:
						case WEIGHTED_MAJORITY_VOTE:
							switch(nodeType){
								case SCORE:
									break;
								case SCORE_DISTRIBUTION:
									throw new UnsupportedElementException(treeModel);
								default:
									throw new IllegalArgumentException();
							}
							break;
						default:
							switch(nodeType){
								case SCORE:
									throw new UnsupportedElementException(treeModel);
								case SCORE_DISTRIBUTION:
									break;
								default:
									throw new IllegalArgumentException();
							}
							break;
					}
					break;
				default:
					throw new IllegalArgumentException();
			}
		}
	}

	@Override
	public void createEvaluateMethod(TranslationContext context){

		if(hasSoleTargetField()){
			super.createEvaluateMethod(context);
		} else

		{
			MiningModel miningModel = getModel();

			List<TargetField> targetFields = getMultipleTargetFields();

			MiningFunction miningFunction = miningModel.requireMiningFunction();
			switch(miningFunction){
				case REGRESSION:
					{
						JMethod multiRegressorMethod = translateMultiRegressor(context);

						createEvaluateMultiRegressionMethod(multiRegressorMethod, targetFields, context);
					}
					break;
				case CLASSIFICATION:
					{
						translateMultiClassifier(context);
					}
					break;
				default:
					throw new UnsupportedAttributeException(miningModel, miningFunction);
			}
		}
	}

	@Override
	public JMethod translateRegressor(TranslationContext context){
		MiningModel miningModel = getModel();

		Segmentation segmentation = miningModel.requireSegmentation();

		JMethod evaluateMethod = createEvaluatorMethod(Value.class, segmentation, true, context);

		try {
			context.pushScope(new MethodScope(evaluateMethod));

			translateValueAggregatorSegmentation(segmentation, context);
		} finally {
			context.popScope();
		}

		return evaluateMethod;
	}

	@Override
	public JMethod translateClassifier(TranslationContext context){
		MiningModel miningModel = getModel();

		Segmentation segmentation = miningModel.requireSegmentation();

		JMethod evaluateMethod = createEvaluatorMethod(Classification.class, segmentation, true, context);

		try {
			context.pushScope(new MethodScope(evaluateMethod));

			Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
			switch(multipleModelMethod){
				case MAJORITY_VOTE:
				case WEIGHTED_MAJORITY_VOTE:
					translateVoteAggregatorSegmentation(segmentation, context);
					break;
				default:
					translateProbabilityAggregatorSegmentation(segmentation, context);
					break;
			}
		} finally {
			context.popScope();
		}

		return evaluateMethod;
	}

	@Override
	public FieldInfoMap getFieldInfos(Set<? extends PMMLObject> bodyObjects, TranslationContext context){
		Segmentation segmentation = (Segmentation)Iterables.getOnlyElement(bodyObjects);

		Set<Node> nodes = new LinkedHashSet<>();

		List<Segment> segments = segmentation.requireSegments();
		for(Segment segment : segments){
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			Node node = treeModel.getNode();

			nodes.add(node);
		}

		FieldInfoMap fieldInfos = super.getFieldInfos(nodes, context);

		ArrayInfoMap arrayInfos = getArrayInfos();
		if(!arrayInfos.isEmpty()){
			declareArrayFields(arrayInfos.values());
		}

		fieldInfos = TreeModelTranslator.enhanceFieldInfos(nodes, fieldInfos, arrayInfos, context);

		return fieldInfos;
	}

	private void translateValueAggregatorSegmentation(Segmentation segmentation, TranslationContext context){
		MiningModel miningModel = getModel();

		MathContext mathContext = miningModel.getMathContext();

		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		List<Segment> segments = segmentation.requireSegments();

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(segmentation), context);

		AggregatorBuilder aggregatorBuilder = createValueAggregatorBuilder(segmentation, "aggregator", context);

		List<NodeScoreManager> scoreManagers = new ArrayList<>();

		List<Number> weights = null;

		List<JMethod> methods = new ArrayList<>();

		for(Segment segment : segments){
			@SuppressWarnings("unused")
			True _true = segment.requirePredicate(True.class);
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			Node node = treeModel.getNode();

			NodeScoreManager scoreManager = new NodeScoreManager(context.ref(Number.class), IdentifierUtil.create("scores", node));

			scoreManagers.add(scoreManager);

			switch(multipleModelMethod){
				case SUM:
				case AVERAGE:
				case MEDIAN:
					break;
				case WEIGHTED_SUM:
				case WEIGHTED_AVERAGE:
				case WEIGHTED_MEDIAN:
					{
						if(weights == null){
							weights = new ArrayList<>();
						}

						weights.add(segment.getWeight());
					}
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			JMethod method = createEvaluatorMethod(treeModel, node, scoreManager, fieldInfos, context);

			methods.add(method);

			pullUpDerivedFields(miningModel, treeModel);
		}

		JDefinedClass modelFuncInterface = ensureFunctionalInterface(int.class, context);

		List<Number[]> scoreValues = scoreManagers.stream()
			.map(scoreManager -> scoreManager.getValues())
			.collect(Collectors.toList());

		JClassInitializer valuesInitializer = createClassInitializer(segmentation, scoreValues, context);

		JFieldVar scoresVar = valuesInitializer.initNumberArrayList(IdentifierUtil.create("scores", segmentation), ModelTranslator.getJavaType(miningModel), scoreValues);

		JFieldVar weightsVar = null;

		if(weights != null){
			weightsVar = valuesInitializer.initNumberList(IdentifierUtil.create("weights", segmentation), ModelTranslator.getJavaType(miningModel), weights);
		}

		JDirectInitializer codeInitializer = new JDirectInitializer(context);

		JFieldVar methodsVar = codeInitializer.initLambdas(IdentifierUtil.create("methods", segmentation), modelFuncInterface, methods);

		switch(multipleModelMethod){
			case SUM:
				{
					TargetField targetField = getSoleTargetField();

					Target target = targetField.getTarget();
					if(target != null){
						Number intercept = extractIntercept(target);

						if(intercept != null){
							aggregatorBuilder.update("add", intercept);
						}
					}
				}
				break;
			default:
				break;
		}

		JBlock block = context.block();

		try {
			JForLoop forLoop = block._for();

			JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
			forLoop.test(loopVar.lt(JExpr.lit(segments.size())));
			forLoop.update(loopVar.incr());

			JBlock forBlock = forLoop.body();

			context.pushScope(new Scope(forBlock));

			JVar indexExpr = context.declare(int.class, "index", (methodsVar.invoke("get").arg(loopVar)).invoke("apply").arg((context.getArgumentsVariable()).getExpression()));

			context._returnIf(indexExpr.eq(NodeScoreManager.RESULT_MISSING), JExpr._null());

			JExpression scoreExpr = (scoresVar.invoke("get").arg(loopVar)).component(indexExpr);

			switch(multipleModelMethod){
				case SUM:
				case AVERAGE:
				case MEDIAN:
					aggregatorBuilder.update("add", scoreExpr);
					break;
				case WEIGHTED_SUM:
				case WEIGHTED_AVERAGE:
				case WEIGHTED_MEDIAN:
					JExpression weightExpr = weightsVar.invoke("get").arg(loopVar);

					aggregatorBuilder.update("add", scoreExpr, weightExpr);
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}
		} finally {
			context.popScope();
		}

		JInvocation valueInit = createValueAggregatorInvocation(segmentation, aggregatorBuilder);

		context._return(valueInit);
	}

	private JMethod translateMultiRegressor(TranslationContext context){
		MiningModel miningModel = getModel();

		Segmentation segmentation = miningModel.requireSegmentation();

		JMethod evaluateMethod = createEvaluatorMethod(Number[].class, segmentation, true, context);

		try {
			context.pushScope(new MethodScope(evaluateMethod));

			translateMultiValueAggregatorSegmentation(segmentation, context);
		} finally {
			context.popScope();
		}

		return evaluateMethod;
	}

	private void translateMultiValueAggregatorSegmentation(Segmentation segmentation, TranslationContext context){
		MiningModel miningModel = getModel();

		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		List<Segment> segments = segmentation.requireSegments();

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(segmentation), context);

		List<TargetField> targetFields = getMultipleTargetFields();

		List<String> targetFieldNames = targetFields.stream()
			.map(TargetField::getName)
			.collect(Collectors.toList());

		List<AggregatorBuilder> aggregatorBuilders = new ArrayList<>();

		for(TargetField targetField : targetFields){
			AggregatorBuilder aggregatorBuilder = createValueAggregatorBuilder(segmentation, IdentifierUtil.create("aggregator", targetField.getName()), context);

			aggregatorBuilders.add(aggregatorBuilder);
		}

		List<NodeMultiScoreManager> multiScoreManagers = new ArrayList<>();

		List<Number> weights = null;

		List<JMethod> methods = new ArrayList<>();

		for(Segment segment : segments){
			@SuppressWarnings("unused")
			True _true = segment.requirePredicate(True.class);
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			Node node = treeModel.getNode();

			NodeMultiScoreManager multiScoreManager = new NodeMultiScoreManager(context.ref(Number[].class), IdentifierUtil.create("scores", node), targetFieldNames);

			multiScoreManagers.add(multiScoreManager);

			switch(multipleModelMethod){
				case SUM:
				case AVERAGE:
				case MEDIAN:
					break;
				case WEIGHTED_SUM:
				case WEIGHTED_AVERAGE:
				case WEIGHTED_MEDIAN:
					{
						if(weights == null){
							weights = new ArrayList<>();
						}

						weights.add(segment.getWeight());
					}
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			JMethod method = createEvaluatorMethod(treeModel, node, multiScoreManager, fieldInfos, context);

			methods.add(method);

			pullUpDerivedFields(miningModel, treeModel);
		}

		JDefinedClass modelFuncInterface = ensureFunctionalInterface(int.class, context);

		List<Number[][]> scoreValues = multiScoreManagers.stream()
			.map(multiScoreManager -> multiScoreManager.getValues())
			.collect(Collectors.toList());

		JClassInitializer valuesInitializer = createClassInitializer(segmentation, scoreValues, targetFields.size(), context);

		JFieldVar scoresVar = valuesInitializer.initNumberMatrixList(IdentifierUtil.create("scores", segmentation), ModelTranslator.getJavaType(miningModel), scoreValues, targetFields.size());

		JFieldVar weightsVar = null;

		if(weights != null){
			weightsVar = valuesInitializer.initNumberList(IdentifierUtil.create("weights", segmentation), ModelTranslator.getJavaType(miningModel), weights);
		}

		JDirectInitializer codeInitializer = new JDirectInitializer(context);

		JFieldVar methodsVar = codeInitializer.initLambdas(IdentifierUtil.create("methods", segmentation), modelFuncInterface, methods);

		switch(multipleModelMethod){
			case SUM:
				{
					for(int i = 0; i < targetFields.size(); i++){
						TargetField targetField = targetFields.get(i);
						AggregatorBuilder aggregatorBuilder = aggregatorBuilders.get(i);

						Target target = targetField.getTarget();
						if(target != null){
							Number intercept = extractIntercept(target);

							if(intercept != null){
								aggregatorBuilder.update("add", intercept);
							}
						}
					}
				}
				break;
			default:
				break;
		}

		JBlock block = context.block();

		try {
			JForLoop forLoop = block._for();

			JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
			forLoop.test(loopVar.lt(JExpr.lit(segments.size())));
			forLoop.update(loopVar.incr());

			JBlock forBlock = forLoop.body();

			context.pushScope(new Scope(forBlock));

			JVar indexExpr = context.declare(int.class, "index", (methodsVar.invoke("get").arg(loopVar)).invoke("apply").arg((context.getArgumentsVariable()).getExpression()));

			context._returnIf(indexExpr.eq(NodeMultiScoreManager.RESULT_MISSING), JExpr._null());

			JVar scoreVar = context.declare(Number[].class, "score", (scoresVar.invoke("get").arg(loopVar)).component(indexExpr));

			for(int i = 0; i < aggregatorBuilders.size(); i++){
				AggregatorBuilder aggregatorBuilder = aggregatorBuilders.get(i);

				JExpression scoreExpr = scoreVar.component(JExpr.lit(i));

				switch(multipleModelMethod){
					case SUM:
					case AVERAGE:
					case MEDIAN:
						aggregatorBuilder.update("add", scoreExpr);
						break;
					case WEIGHTED_SUM:
					case WEIGHTED_AVERAGE:
					case WEIGHTED_MEDIAN:
						JExpression weightExpr = weightsVar.invoke("get").arg(loopVar);

						aggregatorBuilder.update("add", scoreExpr, weightExpr);
						break;
					default:
						throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
				}
			}
		} finally {
			context.popScope();
		}

		JArray resultArray = JExpr.newArray(context.ref(Number.class));

		for(AggregatorBuilder aggregatorBuilder : aggregatorBuilders){
			JInvocation valueInit = createValueAggregatorInvocation(segmentation, aggregatorBuilder);

			resultArray.add(valueInit.invoke("getValue"));
		}

		context._return(resultArray);
	}

	private void translateVoteAggregatorSegmentation(Segmentation segmentation, TranslationContext context){
		MiningModel miningModel = getModel();

		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		List<Segment> segments = segmentation.requireSegments();

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(segmentation), context);

		ValueFactoryRef valueFactoryRef = context.getValueFactoryVariable();

		AggregatorBuilder aggregatorBuilder = new AggregatorBuilder(context);

		switch(multipleModelMethod){
			case MAJORITY_VOTE:
			case WEIGHTED_MAJORITY_VOTE:
				aggregatorBuilder.construct(context.genericRef(VoteAggregator.class, Object.class, context.getNumberTypeVariable()), "aggregator", valueFactoryRef);
				break;
			default:
				throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
		}

		TargetField targetField = getSoleTargetField();

		NodeVoteManager voteManager = new NodeVoteManager(context, context.ref(Object.class), IdentifierUtil.create("votes", segmentation));

		List<Number> weights = null;

		List<JMethod> methods = new ArrayList<>();

		for(Segment segment : segments){
			@SuppressWarnings("unused")
			True _true = segment.requirePredicate(True.class);
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			Node node = treeModel.getNode();

			switch(multipleModelMethod){
				case MAJORITY_VOTE:
					break;
				case WEIGHTED_MAJORITY_VOTE:
					{
						if(weights == null){
							weights = new ArrayList<>();
						}

						weights.add(segment.getWeight());
					}
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			JMethod method = createEvaluatorMethod(treeModel, node, voteManager, fieldInfos, context);

			methods.add(method);

			pullUpDerivedFields(miningModel, treeModel);
		}

		JDefinedClass modelFuncInterface = ensureFunctionalInterface(int.class, context);

		List<Object> votes = voteManager.getElements().stream()
			.map(vote -> TypeUtil.parseOrCast(targetField.getDataType(), vote))
			.collect(Collectors.toList());

		JDirectInitializer codeInitializer = new JDirectInitializer(context);

		JFieldVar votesVar = codeInitializer.initTargetCategories(IdentifierUtil.create("votes", segmentation), votes);

		JFieldVar weightsVar = null;

		if(weights != null){
			weightsVar = codeInitializer.initNumberList(IdentifierUtil.create("weights", segmentation), ModelTranslator.getJavaType(miningModel), weights);
		}

		JFieldVar methodsVar = codeInitializer.initLambdas(IdentifierUtil.create("methods", segmentation), modelFuncInterface, methods);

		JBlock block = context.block();

		try {
			JForLoop forLoop = block._for();

			JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
			forLoop.test(loopVar.lt(JExpr.lit(segments.size())));
			forLoop.update(loopVar.incr());

			JBlock forBlock = forLoop.body();

			context.pushScope(new Scope(forBlock));

			JVar indexExpr = context.declare(int.class, "index", (methodsVar.invoke("get").arg(loopVar)).invoke("apply").arg((context.getArgumentsVariable()).getExpression()));

			context._returnIf(indexExpr.eq(NodeVoteManager.RESULT_MISSING), JExpr._null());

			JExpression voteExpr = votesVar.invoke("get").arg(indexExpr);

			switch(multipleModelMethod){
				case MAJORITY_VOTE:
					aggregatorBuilder.update("add", voteExpr);
					break;
				case WEIGHTED_MAJORITY_VOTE:
					JExpression weightExpr = weightsVar.invoke("get").arg(loopVar);

					aggregatorBuilder.update("add", voteExpr, weightExpr);
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}
		} finally {
			context.popScope();
		}

		JVar aggregatorVar = aggregatorBuilder.getVariable();

		JVar valuesVar = context.declare(context.getValueMapType(), "values", aggregatorVar.invoke("sumMap"));

		context.add(context.staticInvoke(ValueUtil.class, "normalizeSimpleMax", valuesVar));

		context._return(context._new(ProbabilityDistribution.class, valuesVar));
	}

	private void translateProbabilityAggregatorSegmentation(Segmentation segmentation, TranslationContext context){
		MiningModel miningModel = getModel();

		MathContext mathContext = miningModel.getMathContext();

		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		List<Segment> segments = segmentation.requireSegments();

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(segmentation), context);

		ValueFactoryRef valueFactoryRef = context.getValueFactoryVariable();

		AggregatorBuilder aggregatorBuilder = new AggregatorBuilder(context);

		switch(multipleModelMethod){
			case AVERAGE:
				aggregatorBuilder.construct(ProbabilityAggregator.Average.class, "aggregator", valueFactoryRef);
				break;
			case WEIGHTED_AVERAGE:
				aggregatorBuilder.construct(ProbabilityAggregator.WeightedAverage.class, "aggregator", valueFactoryRef);
				break;
			default:
				throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
		}

		List<?> categories = getTargetCategories();

		List<NodeScoreDistributionManager<?>> scoreDistributionManagers = new ArrayList<>();

		List<Number> weights = null;

		List<JMethod> methods = new ArrayList<>();

		for(Segment segment : segments){
			@SuppressWarnings("unused")
			True _true = segment.requirePredicate(True.class);
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			Node node = treeModel.getNode();

			ValueFactory<Number> valueFactory = ModelTranslator.getValueFactory(treeModel);

			NodeScoreDistributionManager<?> scoreDistributionManager = new NodeScoreDistributionManager<>(valueFactory, context.ref(Number[].class), IdentifierUtil.create("scores", node), categories);

			scoreDistributionManagers.add(scoreDistributionManager);

			switch(multipleModelMethod){
				case AVERAGE:
					break;
				case WEIGHTED_AVERAGE:
					{
						if(weights == null){
							weights = new ArrayList<>();
						}

						weights.add(segment.getWeight());
					}
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			JMethod method = createEvaluatorMethod(treeModel, node, scoreDistributionManager, fieldInfos, context);

			methods.add(method);

			pullUpDerivedFields(miningModel, treeModel);
		}

		JDefinedClass modelFuncInterface = ensureFunctionalInterface(int.class, context);

		List<Number[][]> scoreValues = scoreDistributionManagers.stream()
			.map(scoreDistributionManager -> scoreDistributionManager.getValues())
			.collect(Collectors.toList());

		JClassInitializer valuesInitializer = createClassInitializer(segmentation, scoreValues, categories.size(), context);

		JFieldVar scoresVar = valuesInitializer.initNumberMatrixList(IdentifierUtil.create("scores", segmentation), ModelTranslator.getJavaType(miningModel), scoreValues, categories.size());

		JFieldVar weightsVar = null;

		if(weights != null){
			weightsVar = valuesInitializer.initNumberList(IdentifierUtil.create("weights", segmentation), ModelTranslator.getJavaType(miningModel), weights);
		}

		JDirectInitializer codeInitializer = new JDirectInitializer(context);

		JFieldVar methodsVar = codeInitializer.initLambdas(IdentifierUtil.create("methods", segmentation), modelFuncInterface, methods);

		JFieldVar categoriesVar = codeInitializer.initTargetCategories("targetCategories", categories);

		aggregatorBuilder.update("init", categoriesVar);

		JBlock block = context.block();

		try {
			JForLoop forLoop = block._for();

			JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
			forLoop.test(loopVar.lt(JExpr.lit(segments.size())));
			forLoop.update(loopVar.incr());

			JBlock forBlock = forLoop.body();

			context.pushScope(new Scope(forBlock));

			JVar indexExpr = context.declare(int.class, "index", (methodsVar.invoke("get").arg(loopVar)).invoke("apply").arg((context.getArgumentsVariable()).getExpression()));

			context._returnIf(indexExpr.eq(NodeScoreDistributionManager.RESULT_MISSING), JExpr._null());

			JExpression scoreExpr = (scoresVar.invoke("get").arg(loopVar)).component(indexExpr);

			switch(multipleModelMethod){
				case AVERAGE:
					aggregatorBuilder.update("add", scoreExpr);
					break;
				case WEIGHTED_AVERAGE:
					JExpression weightExpr = weightsVar.invoke("get").arg(loopVar);

					aggregatorBuilder.update("add", scoreExpr, weightExpr);
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}
		} finally {
			context.popScope();
		}

		JVar aggregatorVar = aggregatorBuilder.getVariable();

		JInvocation valueMapInit;

		switch(multipleModelMethod){
			case AVERAGE:
				valueMapInit = aggregatorVar.invoke("averageMap");
				break;
			case WEIGHTED_AVERAGE:
				valueMapInit = aggregatorVar.invoke("weightedAverageMap");
				break;
			default:
				throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
		}

		context._return(context._new(ProbabilityDistribution.class, valueMapInit));
	}

	private JMethod translateMultiClassifier(TranslationContext context){
		MiningModel miningModel = getModel();

		List<TargetField> targetFields = getMultipleTargetFields();

		Segmentation segmentation = miningModel.requireSegmentation();

		JMethod evaluateClassificationMethod = createEvaluatorMethod("evaluateClassification", context);

		try {
			context.pushScope(new MethodScope(evaluateClassificationMethod));

			JDefinedClass argumentsClazz = ensureArgumentsType(context);

			EvaluationContextRef contextRef = context.getContextVariable();

			context.declare(argumentsClazz, Scope.VAR_ARGUMENTS, context._new(argumentsClazz, contextRef.getExpression()));

			translateMultiProbabilityAggregatorSegmentation(segmentation, targetFields, context);
		} finally {
			context.popScope();
		}

		return evaluateClassificationMethod;
	}

	private void translateMultiProbabilityAggregatorSegmentation(Segmentation segmentation, List<TargetField> targetFields, TranslationContext context){
		MiningModel miningModel = getModel();

		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		List<Segment> segments = segmentation.requireSegments();

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(segmentation), context);

		ValueFactoryRef valueFactoryRef = context.getValueFactoryVariable();

		Map<String, List<?>> targetCategories = new LinkedHashMap<>();

		for(TargetField targetField : targetFields){
			List<?> categories = targetField.getCategories();

			targetCategories.put(targetField.getName(), categories);
		}

		List<AggregatorBuilder> aggregatorBuilders = new ArrayList<>();

		for(TargetField targetField : targetFields){
			AggregatorBuilder aggregatorBuilder = new AggregatorBuilder(context);

			String name = IdentifierUtil.create("aggregator", targetField.getName());

			switch(multipleModelMethod){
				case AVERAGE:
					aggregatorBuilder.construct(ProbabilityAggregator.Average.class, name, valueFactoryRef);
					break;
				case WEIGHTED_AVERAGE:
					aggregatorBuilder.construct(ProbabilityAggregator.WeightedAverage.class, name, valueFactoryRef);
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			aggregatorBuilders.add(aggregatorBuilder);
		}

		List<NodeMultiScoreDistributionManager<?>> multiScoreDistributionManagers = new ArrayList<>();

		List<Number> weights = null;

		List<JMethod> methods = new ArrayList<>();

		for(Segment segment : segments){
			@SuppressWarnings("unused")
			True _true = segment.requirePredicate(True.class);
			TreeModel treeModel = segment.requireModel(TreeModel.class);

			Node node = treeModel.getNode();

			ValueFactory<Number> valueFactory = ModelTranslator.getValueFactory(treeModel);

			NodeMultiScoreDistributionManager<?> multiScoreDistributionManager = new NodeMultiScoreDistributionManager<>(valueFactory, context.ref(Number[].class), IdentifierUtil.create("scores", node), targetCategories);

			multiScoreDistributionManagers.add(multiScoreDistributionManager);

			switch(multipleModelMethod){
				case AVERAGE:
					break;
				case WEIGHTED_AVERAGE:
					{
						if(weights == null){
							weights = new ArrayList<>();
						}

						weights.add(segment.getWeight());
					}
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			JMethod method = createEvaluatorMethod(treeModel, node, multiScoreDistributionManager, fieldInfos, context);

			methods.add(method);

			pullUpDerivedFields(miningModel, treeModel);
		}

		JDefinedClass modelFuncInterface = ensureFunctionalInterface(int.class, context);

		List<Number[][]> scoreValues = multiScoreDistributionManagers.stream()
			.map(multiScoreDistributionManager -> multiScoreDistributionManager.getValues())
			.collect(Collectors.toList());

		int size = 0;

		for(List<?> categories : targetCategories.values()){
			size += categories.size();
		}

		JClassInitializer valuesInitializer = createClassInitializer(segmentation, scoreValues, size, context);

		JFieldVar scoresVar = valuesInitializer.initNumberMatrixList(IdentifierUtil.create("scores", segmentation), ModelTranslator.getJavaType(miningModel), scoreValues, size);

		JFieldVar weightsVar = null;

		if(weights != null){
			weightsVar = valuesInitializer.initNumberList(IdentifierUtil.create("weights", segmentation), ModelTranslator.getJavaType(miningModel), weights);
		}

		JDirectInitializer codeInitializer = new JDirectInitializer(context);

		JFieldVar methodsVar = codeInitializer.initLambdas(IdentifierUtil.create("methods", segmentation), modelFuncInterface, methods);

		for(int i = 0; i < targetFields.size(); i++){
			TargetField targetField = targetFields.get(i);
			AggregatorBuilder aggregatorBuilder = aggregatorBuilders.get(i);

			List<?> categories = targetCategories.get(targetField.getName());

			JFieldVar categoriesVar = codeInitializer.initTargetCategories(IdentifierUtil.create("targetCategories", targetField.getName()), categories);

			aggregatorBuilder.update("init", categoriesVar);
		}

		JBlock block = context.block();

		try {
			JForLoop forLoop = block._for();

			JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
			forLoop.test(loopVar.lt(JExpr.lit(segments.size())));
			forLoop.update(loopVar.incr());

			JBlock forBlock = forLoop.body();

			context.pushScope(new Scope(forBlock));

			JVar indexExpr = context.declare(int.class, "index", (methodsVar.invoke("get").arg(loopVar)).invoke("apply").arg((context.getArgumentsVariable()).getExpression()));

			context._returnIf(indexExpr.eq(NodeMultiScoreDistributionManager.RESULT_MISSING), createMissingResultsInvocation(targetFields, context));

			JVar scoreVar = context.declare(Number[].class, "score", (scoresVar.invoke("get").arg(loopVar)).component(indexExpr));

			int offset = 0;

			for(int i = 0; i < targetFields.size(); i++){
				TargetField targetField = targetFields.get(i);
				AggregatorBuilder aggregatorBuilder = aggregatorBuilders.get(i);

				List<?> categories = targetCategories.get(targetField.getName());

				JInvocation probabilitiesInvocation = context.staticInvoke(Arrays.class, "copyOfRange", scoreVar, JExpr.lit(offset), JExpr.lit(offset + categories.size()));

				switch(multipleModelMethod){
					case AVERAGE:
						aggregatorBuilder.update("add", probabilitiesInvocation);
						break;
					case WEIGHTED_AVERAGE:
						JExpression weightExpr = weightsVar.invoke("get").arg(loopVar);

						aggregatorBuilder.update("add", probabilitiesInvocation, weightExpr);
						break;
					default:
						throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
				}

				offset += categories.size();
			}
		} finally {
			context.popScope();
		}

		JVar resultsVar = context.declare(context.genericRef(Map.class, String.class, Object.class), "results", context._new(LinkedHashMap.class));

		JMethod createProbabilityDistributionMethod = ensureCreateProbabilityDistributionMethod(context);

		for(int i = 0; i < targetFields.size(); i++){
			TargetField targetField = targetFields.get(i);
			AggregatorBuilder aggregatorBuilder = aggregatorBuilders.get(i);

			JVar aggregatorVar = aggregatorBuilder.getVariable();

			JInvocation valueMapInit;

			switch(multipleModelMethod){
				case AVERAGE:
					valueMapInit = aggregatorVar.invoke("averageMap");
					break;
				case WEIGHTED_AVERAGE:
					valueMapInit = aggregatorVar.invoke("weightedAverageMap");
					break;
				default:
					throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
			}

			JInvocation classificationInvocation = JExpr.invoke(createProbabilityDistributionMethod)
				.arg(valueMapInit)
				.arg(PMMLObjectUtil.createExpression(targetField.getDataType(), context));

			context.add(resultsVar.invoke("put").arg(targetField.getName()).arg(classificationInvocation));
		}

		context._return(resultsVar);
	}

	private <S> JMethod createEvaluatorMethod(TreeModel treeModel, Node node, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		JDefinedClass treeModelClazz = PMMLObjectUtil.createMemberClass(Modifiers.PRIVATE_STATIC_FINAL, IdentifierUtil.create(TreeModel.class.getSimpleName(), treeModel), context);

		try {
			context.pushOwner(treeModelClazz);

			JMethod method = createEvaluatorMethod(int.class, node, false, context);

			try {
				context.pushScope(new MethodScope(method));

				TreeModelTranslator.translateNode(treeModel, node, scorer, fieldInfos, context);

				return method;
			} finally {
				context.popScope();
			}
		} finally {
			context.popOwner();
		}
	}

	static
	private JClassInitializer createClassInitializer(Segmentation segmentation, List<Number[]> scoreValues, TranslationContext context){
		int count = 0;

		for(Number[] scoreValue : scoreValues){
			count += scoreValue.length;
		}

		return createClassInitializer(segmentation, count, context);
	}

	static
	private JClassInitializer createClassInitializer(Segmentation segmentation, List<Number[][]> scoreValues, int length, TranslationContext context){
		int count = 0;

		for(Number[][] scoreValue : scoreValues){
			count += (scoreValue.length * length);
		}

		return createClassInitializer(segmentation, count, context);
	}

	static
	private JClassInitializer createClassInitializer(Segmentation segmentation, int count, TranslationContext context){

		if(JResourceInitializerFactory.isEnabled(count)){
			JResourceInitializerFactory resourceInitializerFactory = JResourceInitializerFactory.getInstance();

			return resourceInitializerFactory.newResourceInitializer(IdentifierUtil.create(Segmentation.class.getSimpleName(), segmentation), context);
		}

		return new JDirectInitializer(context);
	}

	static
	private AggregatorBuilder createValueAggregatorBuilder(Segmentation segmentation, String name, TranslationContext context){
		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();
		List<Segment> segments = segmentation.requireSegments();

		ValueFactoryRef valueFactoryRef = context.getValueFactoryVariable();

		AggregatorBuilder aggregatorBuilder = new AggregatorBuilder(context);

		switch(multipleModelMethod){
			case SUM:
			case AVERAGE:
				aggregatorBuilder.construct(ValueAggregator.UnivariateStatistic.class, name, valueFactoryRef);
				break;
			case MEDIAN:
				aggregatorBuilder.construct(ValueAggregator.Median.class, name, valueFactoryRef, segments.size());
				break;
			case WEIGHTED_SUM:
			case WEIGHTED_AVERAGE:
				aggregatorBuilder.construct(ValueAggregator.WeightedUnivariateStatistic.class, name, valueFactoryRef);
				break;
			case WEIGHTED_MEDIAN:
				aggregatorBuilder.construct(ValueAggregator.WeightedMedian.class, name, valueFactoryRef, segments.size());
				break;
			default:
				throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
		}

		return aggregatorBuilder;
	}

	static
	private JInvocation createValueAggregatorInvocation(Segmentation segmentation, AggregatorBuilder aggregatorBuilder){
		Segmentation.MultipleModelMethod multipleModelMethod = segmentation.requireMultipleModelMethod();

		JVar aggregatorVar = aggregatorBuilder.getVariable();

		switch(multipleModelMethod){
			case SUM:
				return aggregatorVar.invoke("sum");
			case WEIGHTED_SUM:
				return aggregatorVar.invoke("weightedSum");
			case AVERAGE:
				return aggregatorVar.invoke("average");
			case WEIGHTED_AVERAGE:
				return aggregatorVar.invoke("weightedAverage");
			case MEDIAN:
				return aggregatorVar.invoke("median");
			case WEIGHTED_MEDIAN:
				return aggregatorVar.invoke("weightedMedian");
			default:
				throw new UnsupportedAttributeException(segmentation, multipleModelMethod);
		}
	}
}