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
package org.jpmml.translator.tree;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.google.common.base.Functions;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Iterables;
import com.google.common.collect.ListMultimap;
import com.google.common.collect.Streams;
import com.sun.codemodel.JBlock;
import com.sun.codemodel.JCase;
import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JInvocation;
import com.sun.codemodel.JMethod;
import com.sun.codemodel.JStatement;
import com.sun.codemodel.JSwitch;
import com.sun.codemodel.JType;
import com.sun.codemodel.JVar;
import org.dmg.pmml.ComplexArray;
import org.dmg.pmml.DataField;
import org.dmg.pmml.DataType;
import org.dmg.pmml.False;
import org.dmg.pmml.Field;
import org.dmg.pmml.HasFieldReference;
import org.dmg.pmml.MiningFunction;
import org.dmg.pmml.OpType;
import org.dmg.pmml.PMML;
import org.dmg.pmml.PMMLObject;
import org.dmg.pmml.Predicate;
import org.dmg.pmml.SimplePredicate;
import org.dmg.pmml.SimpleSetPredicate;
import org.dmg.pmml.TextIndex;
import org.dmg.pmml.True;
import org.dmg.pmml.Visitor;
import org.dmg.pmml.VisitorAction;
import org.dmg.pmml.tree.Node;
import org.dmg.pmml.tree.PMMLAttributes;
import org.dmg.pmml.tree.TreeModel;
import org.jpmml.codemodel.JIfStatement;
import org.jpmml.evaluator.Classification;
import org.jpmml.evaluator.ProbabilityDistribution;
import org.jpmml.evaluator.TargetField;
import org.jpmml.evaluator.TokenizedString;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.Vote;
import org.jpmml.evaluator.java.JavaModel;
import org.jpmml.model.InvalidElementException;
import org.jpmml.model.MissingAttributeException;
import org.jpmml.model.UnsupportedAttributeException;
import org.jpmml.model.UnsupportedElementException;
import org.jpmml.model.visitors.AbstractVisitor;
import org.jpmml.translator.ArrayFpPrimitiveEncoder;
import org.jpmml.translator.ArrayInfo;
import org.jpmml.translator.ArrayInfoMap;
import org.jpmml.translator.Encoder;
import org.jpmml.translator.FieldInfo;
import org.jpmml.translator.FieldInfoMap;
import org.jpmml.translator.FpPrimitiveEncoder;
import org.jpmml.translator.FunctionInvocation;
import org.jpmml.translator.IdentifierUtil;
import org.jpmml.translator.JResourceInitializer;
import org.jpmml.translator.JResourceInitializerFactory;
import org.jpmml.translator.MethodScope;
import org.jpmml.translator.ModelTranslator;
import org.jpmml.translator.Modifiers;
import org.jpmml.translator.OperableRef;
import org.jpmml.translator.OrdinalEncoder;
import org.jpmml.translator.OrdinalRef;
import org.jpmml.translator.PMMLObjectUtil;
import org.jpmml.translator.Scope;
import org.jpmml.translator.TermFrequencyEncoder;
import org.jpmml.translator.TextIndexUtil;
import org.jpmml.translator.TranslationContext;

public class TreeModelTranslator extends ModelTranslator<TreeModel> {

	private NodeType nodeType = null;


	public TreeModelTranslator(PMML pmml, TreeModel treeModel){
		super(pmml, treeModel);

		TreeModel.MissingValueStrategy missingValueStrategy = treeModel.getMissingValueStrategy();
		switch(missingValueStrategy){
			case NONE:
			case NULL_PREDICTION:
				break;
			default:
				throw new UnsupportedAttributeException(treeModel, missingValueStrategy);
		}

		TreeModel.NoTrueChildStrategy noTrueChildStrategy = treeModel.getNoTrueChildStrategy();
		switch(noTrueChildStrategy){
			case RETURN_LAST_PREDICTION:
			case RETURN_NULL_PREDICTION:
				break;
			default:
				throw new UnsupportedAttributeException(treeModel, noTrueChildStrategy);
		}

		NodeType nodeType = inferNodeType(treeModel);

		MiningFunction miningFunction = treeModel.requireMiningFunction();
		switch(miningFunction){
			case REGRESSION:
				switch(nodeType){
					case SCORE:
						break;
					case SCORE_DISTRIBUTION:
						throw new InvalidElementException(treeModel);
					default:
						throw new IllegalArgumentException();
				}
				break;
			case CLASSIFICATION:
				switch(nodeType){
					case SCORE:
						checkSoleTargetField(treeModel);
						break;
					case SCORE_DISTRIBUTION:
						break;
					default:
						throw new IllegalArgumentException();
				}
				break;
			default:
				throw new UnsupportedAttributeException(treeModel, miningFunction);
		}

		setNodeType(nodeType);

		Node root = treeModel.requireNode();

		@SuppressWarnings("unused")
		True _true = root.requirePredicate(True.class);
	}

	@Override
	public void createEvaluateMethod(TranslationContext context){

		if(hasSoleTargetField()){
			super.createEvaluateMethod(context);
		} else

		{
			TreeModel treeModel = getModel();

			List<TargetField> targetFields = getMultipleTargetFields();

			MiningFunction miningFunction = treeModel.requireMiningFunction();
			switch(miningFunction){
				case REGRESSION:
					{
						JMethod multiRegressorMethod = translateMultiRegressor(context);

						createEvaluateMultiRegressionMethod(multiRegressorMethod, targetFields, context);
					}
					break;
				case CLASSIFICATION:
					{
						JMethod multiClassifierMethod = translateMultiClassifier(context);

						createEvaluateMultiClassificationMethod(multiClassifierMethod, targetFields, context);
					}
					break;
				default:
					throw new UnsupportedAttributeException(treeModel, miningFunction);
			}
		}
	}

	@Override
	public JMethod translateRegressor(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		NodeScoreManager scoreManager = new NodeScoreManager(context.ref(Number.class), IdentifierUtil.create("scores", node));

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(node), context);

		JMethod evaluateNodeMethod = createEvaluatorMethod(int.class, node, false, context);

		try {
			context.pushScope(new MethodScope(evaluateNodeMethod));

			translateNode(treeModel, node, scoreManager, fieldInfos, context);
		} finally {
			context.popScope();
		}

		JFieldVar scoresVar = initScoresVar(treeModel, scoreManager, context);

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
				return translateVoteClassifier(context);
			case SCORE_DISTRIBUTION:
				return translateScoreDistributionClassifier(context);
			default:
				throw new IllegalArgumentException();
		}
	}

	@Override
	public FieldInfoMap getFieldInfos(Set<? extends PMMLObject> bodyObjects, TranslationContext context){
		FieldInfoMap fieldInfos = super.getFieldInfos(bodyObjects, context);

		ArrayInfoMap arrayInfos = getArrayInfos();
		if(!arrayInfos.isEmpty()){
			declareArrayFields(arrayInfos.values());
		}

		fieldInfos = TreeModelTranslator.enhanceFieldInfos(bodyObjects, fieldInfos, arrayInfos, context);

		return fieldInfos;
	}

	private JMethod translateVoteClassifier(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		NodeVoteManager voteManager = new NodeVoteManager(context, context.ref(Object.class), IdentifierUtil.create("scores", node));

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(node), context);

		JMethod evaluateNodeMethod = createEvaluatorMethod(int.class, node, false, context);

		try {
			context.pushScope(new MethodScope(evaluateNodeMethod));

			translateNode(treeModel, node, voteManager, fieldInfos, context);
		} finally {
			context.popScope();
		}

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

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(node), context);

		JMethod evaluateNodeMethod = createEvaluatorMethod(int.class, node, false, context);

		try {
			context.pushScope(new MethodScope(evaluateNodeMethod));

			translateNode(treeModel, node, scoreDistributionManager, fieldInfos, context);
		} finally {
			context.popScope();
		}

		JFieldVar scoresVar = initScoresVar(treeModel, scoreDistributionManager, categories.size(), context);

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

	private JMethod translateMultiRegressor(TranslationContext context){
		TreeModel treeModel = getModel();

		Node node = treeModel.getNode();

		List<String> targetFieldNames = getMultipleTargetFields().stream()
			.map(TargetField::getName)
			.collect(Collectors.toList());

		NodeMultiScoreManager multiScoreManager = new NodeMultiScoreManager(context.ref(Number[].class), IdentifierUtil.create("scores", node), targetFieldNames);

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(node), context);

		JMethod evaluateNodeMethod = createEvaluatorMethod(int.class, node, false, context);

		try {
			context.pushScope(new MethodScope(evaluateNodeMethod));

			translateNode(treeModel, node, multiScoreManager, fieldInfos, context);
		} finally {
			context.popScope();
		}

		JFieldVar scoresVar = initScoresVar(treeModel, multiScoreManager, targetFieldNames.size(), context);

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

	private JMethod translateMultiClassifier(TranslationContext context){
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

		FieldInfoMap fieldInfos = getFieldInfos(Collections.singleton(node), context);

		JMethod evaluateNodeMethod = createEvaluatorMethod(int.class, node, false, context);

		try {
			context.pushScope(new MethodScope(evaluateNodeMethod));

			translateNode(treeModel, node, multiScoreDistributionManager, fieldInfos, context);
		} finally {
			context.popScope();
		}

		int length = 0;

		for(List<?> categories : targetCategories.values()){
			length += categories.size();
		}

		JFieldVar scoresVar = initScoresVar(treeModel, multiScoreDistributionManager, length, context);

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

	public NodeType getNodeType(){
		return this.nodeType;
	}

	private void setNodeType(NodeType nodeType){
		this.nodeType = Objects.requireNonNull(nodeType);
	}

	static
	public NodeType inferNodeType(TreeModel treeModel){
		Set<NodeType> nodeTypes = EnumSet.noneOf(NodeType.class);

		Visitor nodeTypeFinder = new AbstractVisitor(){

			@Override
			public VisitorAction visit(Node node){

				if(node.hasScores()){
					nodeTypes.add(NodeType.SCORE);
				} else

				if(node.hasScoreDistributions()){
					nodeTypes.add(NodeType.SCORE_DISTRIBUTION);
				} else

				{
					Object score = node.getScore();

					if(score != null){
						nodeTypes.add(NodeType.SCORE);
					}
				}

				return super.visit(node);
			}
		};

		nodeTypeFinder.applyTo(treeModel);

		if(nodeTypes.size() != 1){
			throw new InvalidElementException(treeModel);
		}

		return Iterables.getOnlyElement(nodeTypes);
	}

	static
	public <S> void translateNode(TreeModel treeModel, Node root, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		@SuppressWarnings("unused")
		True _true = root.requirePredicate(True.class);

		JBlock block = context.block();

		JIfStatement ifStatement = new JIfStatement(JExpr.TRUE);

		block.add(ifStatement);

		try {
			context.pushScope(new NodeScope(ifStatement));

			translateNode(treeModel, root, collectDependentNodes(root, Collections.emptyList()), null, scorer, fieldInfos, context);
		} finally {
			context.popScope();
		}
	}

	static
	public <S> void translateNode(TreeModel treeModel, Node node, List<Node> dependentNodes, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		S score = scorer.prepare(node);

		NodeScope nodeScope = translatePredicate(treeModel, node, dependentNodes, scorer, fieldInfos, context);

		translateNode(treeModel, node, score, nodeScope, declarableNames, scorer, fieldInfos, context);
	}

	static
	private <S> void translateNode(TreeModel treeModel, Node node, S score, NodeScope nodeScope, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){

		try {
			context.pushScope(nodeScope);

			if(node.hasNodes()){
				List<Node> children = node.getNodes();

				List<NodeGroup> nodeGroups = NodeGroupUtil.group(children);

				if(declarableNames == null){

					if(nodeGroups.size() > 0){
						Map<String, Long> leadingNameCounts = nodeGroups.stream()
							.map(nodeGroup -> {
								Predicate predicate = nodeGroup.getPredicate(0);

								if(predicate instanceof HasFieldReference){
									HasFieldReference<?> hasFieldReference = (HasFieldReference<?>)predicate;

									return hasFieldReference.requireField();
								}

								return null;
							})
							.filter(Objects::nonNull)
							.collect(Collectors.groupingBy(Functions.identity(), Collectors.counting()));

						declarableNames = (leadingNameCounts.entrySet()).stream()
							.filter(entry -> (entry.getValue() > 1L))
							.map(entry -> entry.getKey())
							.collect(Collectors.toCollection(LinkedHashSet::new));
					} else

					{
						declarableNames = Collections.emptySet();
					}
				}

				TreeModel.NoTrueChildStrategy noTrueChildStrategy = treeModel.getNoTrueChildStrategy();
				switch(noTrueChildStrategy){
					case RETURN_NULL_PREDICTION:
						if(score != null){
							score = null;
						}
						break;
					case RETURN_LAST_PREDICTION:
						break;
					default:
						throw new UnsupportedAttributeException(treeModel, noTrueChildStrategy);
				}

				JStatement firstStatement = null;

				int offset = 0;

				for(int i = 0; i < nodeGroups.size(); i++){
					NodeGroup nodeGroup = nodeGroups.get(i);

					translateNodeGroup(treeModel, nodeGroup, nodeGroups, score, declarableNames, scorer, fieldInfos, context);

					JStatement statement = nodeScope.chainContent(offset);

					if(i == 0){
						firstStatement = statement;
					} // End if

					if(i < (nodeGroups.size() - 1)){
						context._comment("break");
					}

					offset = nodeScope.reInit();
				}

				JBlock elseBlock;

				if(firstStatement instanceof JIfStatement){
					JIfStatement ifStatement = (JIfStatement)firstStatement;

					// The else branch is taken by a complementary sibling, so the no true child case is unreachable
					if(ifStatement.hasElse()){
						return;
					}

					elseBlock = ifStatement._else();
				} else

				if(firstStatement instanceof JSwitch){
					JSwitch switchStatement = (JSwitch)firstStatement;

					JCase defaultCase = switchStatement._default();

					elseBlock = defaultCase.body();
				} else

				{
					throw new IllegalStateException();
				}

				context.pushScope(new Scope(elseBlock));

				try {
					scorer.yield(score, context);
				} finally {
					context.popScope();
				}
			} else

			{
				if(score == null){
					throw new MissingAttributeException(node, PMMLAttributes.COMPLEXNODE_SCORE);
				}

				scorer.yield(score, context);
			}
		} finally {
			context.popScope();
		}
	}

	static
	private <S> void translateNodeGroup(TreeModel treeModel, NodeGroup nodeGroup, List<NodeGroup> nodeGroups, S noTrueChildScore, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		List<Node> nodes = nodeGroup;

		if(!declarableNames.isEmpty()){
			Iterator<String> nameIt = declarableNames.iterator();

			while(nameIt.hasNext()){
				String name = nameIt.next();

				if(usesField(nodes, name)){
					FieldInfo fieldInfo = fieldInfos.require(name);

					context.ensureOperable(fieldInfo, (method) -> true);

					nameIt.remove();
				}
			}
		}

		int offset = 0;

		if(nodeGroups.size() == 1){
			offset = translateBinarySwitch(treeModel, nodes, declarableNames, scorer, fieldInfos, context);

			if(offset == 0){
				offset = translateSwitch(treeModel, nodes, declarableNames, scorer, fieldInfos, context);
			} // End if

			if(offset == 0){
				offset = translateComplementaryPair(treeModel, nodes, noTrueChildScore, declarableNames, scorer, fieldInfos, context);
			}
		}

		for(int i = offset; i < nodes.size(); i++){
			Node node = nodes.get(i);

			List<Node> dependentNodes = collectDependentNodes(node, nodes.subList(i + 1, nodes.size()));

			if(i == 0){
				dependentNodes = new ArrayList<>(dependentNodes);

				int index = nodeGroups.indexOf(nodeGroup);
				if(index < 0){
					throw new IllegalArgumentException();
				}

				for(int j = (index + 1); j < nodeGroups.size(); j++){
					NodeGroup siblingNodeGroup = nodeGroups.get(j);

					dependentNodes.addAll(siblingNodeGroup);
				}
			}

			translateNode(treeModel, node, dependentNodes, declarableNames, scorer, fieldInfos, context);
		}
	}

	static
	private <S> int translateBinarySwitch(TreeModel treeModel, List<Node> nodes, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		List<Node> caseNodes = new ArrayList<>();

		Node defaultNode = null;

		String name = null;
		Object value;

		Set<Object> values = new HashSet<>();

		List<Node> levelNodes = nodes;

		while(true){
			Node[] pair = getBinaryPair(levelNodes, name);

			if(pair == null){
				break;
			}

			Node equalNode = pair[0];
			Node notEqualNode = pair[1];

			SimplePredicate equalPredicate = equalNode.requirePredicate(SimplePredicate.class);

			name = equalPredicate.requireField();
			value = equalPredicate.requireValue();

			if(!values.add(value)){
				break;
			}

			caseNodes.add(equalNode);

			defaultNode = notEqualNode;

			if(!notEqualNode.hasNodes()){
				break;
			}

			levelNodes = notEqualNode.getNodes();
		}

		if(caseNodes.size() < 2){
			return 0;
		}

		OrdinalRef ordinalRef = ensureOrdinal(treeModel, caseNodes.get(0), nodes, fieldInfos, context);
		if(ordinalRef == null){
			return 0;
		}

		JSwitch switchStatement = createSwitch(treeModel, ordinalRef, scorer, context);

		for(Node caseNode : caseNodes){
			translateCase(treeModel, caseNode, switchStatement, ordinalRef, declarableNames, scorer, fieldInfos, context);
		}

		S score = scorer.prepare(defaultNode);

		NodeScope nodeScope;

		if(context.isNonMissing(ordinalRef)){
			// The field value is not missing, and is different from all case values
			nodeScope = createBranch(JExpr.TRUE, context);
		} else

		{
			nodeScope = createBranch(ordinalRef.isNotMissing(), context);
		}

		// The mark applies to children only
		nodeScope.markNonMissing(ordinalRef);

		translateNode(treeModel, defaultNode, score, nodeScope, declarableNames, scorer, fieldInfos, context);

		return nodes.size();
	}

	static
	private <S> int translateSwitch(TreeModel treeModel, List<Node> nodes, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		List<Node> caseNodes = collectCaseNodes(nodes);

		if(caseNodes.size() < 2){
			return 0;
		}

		OrdinalRef ordinalRef = ensureOrdinal(treeModel, caseNodes.get(0), nodes.subList(1, nodes.size()), fieldInfos, context);
		if(ordinalRef == null){
			return 0;
		}

		JSwitch switchStatement = createSwitch(treeModel, ordinalRef, scorer, context);

		for(Node caseNode : caseNodes){
			translateCase(treeModel, caseNode, switchStatement, ordinalRef, declarableNames, scorer, fieldInfos, context);
		}

		return caseNodes.size();
	}

	static
	private <S> int translateComplementaryPair(TreeModel treeModel, List<Node> nodes, S noTrueChildScore, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){

		if(nodes.size() != 2){
			return 0;
		}

		Node firstNode = nodes.get(0);
		Node secondNode = nodes.get(1);

		if(!isComplementary(firstNode.requirePredicate(), secondNode.requirePredicate())){
			return 0;
		}

		List<Node> dependentNodes = collectDependentNodes(firstNode, nodes.subList(1, nodes.size()));

		SimplePredicate firstPredicate = firstNode.requirePredicate(SimplePredicate.class);

		OperableRef operableRef = ensureOperable(treeModel, firstPredicate, dependentNodes, fieldInfos, context);

		if(!context.isNonMissing(operableRef)){
			TreeModel.MissingValueStrategy missingValueStrategy = treeModel.getMissingValueStrategy();

			switch(missingValueStrategy){
				case NONE:
					// Both predicates evaluate to UNKNOWN
					scorer.yieldIf(operableRef.isMissing(), noTrueChildScore, context);
					break;
				case NULL_PREDICTION:
					scorer.yieldIf(operableRef.isMissing(), null, context);
					break;
				default:
					throw new UnsupportedAttributeException(treeModel, missingValueStrategy);
			}

			// The mark applies to (subsequent-) siblings and children alike
			context.markNonMissing(operableRef);
		}

		translateNode(treeModel, firstNode, dependentNodes, declarableNames, scorer, fieldInfos, context);

		JBlock block = context.block();

		JIfStatement ifStatement = (JIfStatement)Iterables.getLast(block.getContents());

		S score = scorer.prepare(secondNode);

		// The field value is not missing, and does not satisfy the first predicate
		NodeScope nodeScope = new NodeScope(ifStatement._else());

		translateNode(treeModel, secondNode, score, nodeScope, declarableNames, scorer, fieldInfos, context);

		return nodes.size();
	}

	static
	private OrdinalRef ensureOrdinal(TreeModel treeModel, Node caseNode, List<Node> siblings, FieldInfoMap fieldInfos, TranslationContext context){
		SimplePredicate simplePredicate = caseNode.requirePredicate(SimplePredicate.class);

		List<Node> dependentNodes = collectDependentNodes(caseNode, siblings);

		OperableRef operableRef = ensureOperable(treeModel, simplePredicate, dependentNodes, fieldInfos, context);
		if(operableRef instanceof OrdinalRef){
			return (OrdinalRef)operableRef;
		}

		return null;
	}

	static
	private <S> JSwitch createSwitch(TreeModel treeModel, OrdinalRef ordinalRef, Scorer<S> scorer, TranslationContext context){
		JBlock block = context.block();
		boolean isNonMissing = context.isNonMissing(ordinalRef);

		TreeModel.MissingValueStrategy missingValueStrategy = treeModel.getMissingValueStrategy();
		switch(missingValueStrategy){
			case NONE:
				break;
			case NULL_PREDICTION:
				{
					if(!isNonMissing){
						scorer.yieldIf(ordinalRef.isMissing(), null, context);

						// The mark applies to (subsequent-) siblings and children alike
						context.markNonMissing(ordinalRef);
					}
				}
				break;
			default:
				throw new UnsupportedAttributeException(treeModel, missingValueStrategy);
		}

		return block._switch(ordinalRef.getExpression());
	}

	static
	private <S> void translateCase(TreeModel treeModel, Node node, JSwitch switchStatement, OrdinalRef ordinalRef, Set<String> declarableNames, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		SimplePredicate simplePredicate = node.requirePredicate(SimplePredicate.class);

		OrdinalEncoder encoder = ordinalRef.getEncoder();

		Object value = encoder.encode(simplePredicate.requireValue());

		JCase switchCase = switchStatement._case(ordinalRef.literal(value, context));

		// XXX
		JBlock caseBlock = new JBlock(true, true);

		(switchCase.body()).add(caseBlock);

		S score = scorer.prepare(node);

		NodeScope nodeScope = new NodeScope(caseBlock);

		// The mark applies to children only
		nodeScope.markNonMissing(ordinalRef);

		translateNode(treeModel, node, score, nodeScope, declarableNames, scorer, fieldInfos, context);
	}

	static
	private Node[] getBinaryPair(List<Node> nodes, String name){

		if(nodes.size() != 2){
			return null;
		}

		Node equalNode = null;
		Node notEqualNode = null;

		for(Node node : nodes){
			Predicate predicate = node.requirePredicate();

			if(predicate instanceof SimplePredicate){
				SimplePredicate simplePredicate = (SimplePredicate)predicate;

				SimplePredicate.Operator operator = simplePredicate.requireOperator();
				switch(operator){
					case EQUAL:
						equalNode = node;
						break;
					case NOT_EQUAL:
						notEqualNode = node;
						break;
					default:
						return null;
				}
			} else

			{
				return null;
			}
		}

		if(equalNode == null){
			return null;
		} // End if

		if(notEqualNode == null){
			return null;
		}

		SimplePredicate equalPredicate = equalNode.requirePredicate(SimplePredicate.class);
		SimplePredicate notEqualPredicate = notEqualNode.requirePredicate(SimplePredicate.class);

		if(!Objects.equals(equalPredicate.requireField(), notEqualPredicate.requireField())){
			return null;
		} // End if

		if(!Objects.equals(equalPredicate.requireValue(), notEqualPredicate.requireValue())){
			return null;
		} // End if

		if(name != null){

			if(!Objects.equals(name, equalPredicate.requireField())){
				return null;
			}
		}

		return new Node[]{equalNode, notEqualNode};
	}

	static
	public <S> NodeScope translatePredicate(TreeModel treeModel, Node node, List<Node> dependentNodes, Scorer<S> scorer, FieldInfoMap fieldInfos, TranslationContext context){
		Predicate predicate = node.requirePredicate();

		OperableRef operableRef;

		JExpression valueExpr;

		if(predicate instanceof SimplePredicate){
			SimplePredicate simplePredicate = (SimplePredicate)predicate;

			operableRef = ensureOperable(treeModel, simplePredicate, dependentNodes, fieldInfos, context);

			SimplePredicate.Operator operator = simplePredicate.requireOperator();
			switch(operator){
				case IS_MISSING:
					return createBranch(operableRef.isMissing(), context);
				case IS_NOT_MISSING:
					return createBranch(operableRef.isNotMissing(), context);
				default:
					break;
			}

			Object value = simplePredicate.requireValue();

			switch(operator){
				case EQUAL:
					valueExpr = operableRef.equalTo(value, context);
					break;
				case NOT_EQUAL:
					valueExpr = operableRef.notEqualTo(value, context);
					break;
				case LESS_THAN:
					valueExpr = operableRef.lessThan(value, context);
					break;
				case LESS_OR_EQUAL:
					valueExpr = operableRef.lessOrEqual(value, context);
					break;
				case GREATER_OR_EQUAL:
					valueExpr = operableRef.greaterOrEqual(value, context);
					break;
				case GREATER_THAN:
					valueExpr = operableRef.greaterThan(value, context);
					break;
				default:
					throw new UnsupportedAttributeException(predicate, operator);
			}
		} else

		if(predicate instanceof SimpleSetPredicate){
			SimpleSetPredicate simpleSetPredicate = (SimpleSetPredicate)predicate;

			operableRef = ensureOperable(treeModel, simpleSetPredicate, dependentNodes, fieldInfos, context);

			ComplexArray complexArray = (ComplexArray)simpleSetPredicate.requireArray();

			Collection<?> values = complexArray.getValue();

			SimpleSetPredicate.BooleanOperator booleanOperator = simpleSetPredicate.requireBooleanOperator();
			switch(booleanOperator){
				case IS_IN:
					valueExpr = operableRef.isIn(values, context);
					break;
				case IS_NOT_IN:
					valueExpr = operableRef.isNotIn(values, context);
					break;
				default:
					throw new UnsupportedAttributeException(predicate, booleanOperator);
			}
		} else

		if(predicate instanceof True){
			return createBranch(JExpr.TRUE, context);
		} else

		if(predicate instanceof False){
			return createBranch(JExpr.FALSE, context);
		} else

		{
			throw new UnsupportedElementException(predicate);
		}

		boolean isNonMissing = context.isNonMissing(operableRef);

		TreeModel.MissingValueStrategy missingValueStrategy = treeModel.getMissingValueStrategy();
		switch(missingValueStrategy){
			case NONE:
				{
					if(!isNonMissing){

						if(operableRef.requiresNotMissingCheck()){
							valueExpr = (operableRef.isNotMissing()).cand(valueExpr);
						}
					}

					NodeScope result = createBranch(valueExpr, context);

					if(!isNonMissing){
						// The mark applies to children only
						result.markNonMissing(operableRef);
					}

					return result;
				}
			case NULL_PREDICTION:
				{
					if(!isNonMissing){
						scorer.yieldIf(operableRef.isMissing(), null, context);

						// The mark applies to (subsequent-) siblings and children alike
						context.markNonMissing(operableRef);
					}

					return createBranch(valueExpr, context);
				}
			default:
				throw new UnsupportedAttributeException(treeModel, missingValueStrategy);
		}
	}

	static
	public FieldInfoMap enhanceFieldInfos(Set<? extends PMMLObject> bodyObjects, FieldInfoMap fieldInfos, ArrayInfoMap arrayInfos, TranslationContext context){
		CountingActiveFieldFinder countingActiveFieldFinder = new CountingActiveFieldFinder();

		for(PMMLObject bodyObject : bodyObjects){
			Node node = (Node)bodyObject;

			countingActiveFieldFinder.applyTo(node);
		}

		Map<String, Set<Object>> discreteFieldValues = context.getDiscreteFieldValues();

		Map<ArrayInfo, List<DataField>> arrayInfoElements = new HashMap<>();

		Map<Field<?>, ArrayInfo> fieldArrayInfos = new HashMap<>();

		(arrayInfos.values()).stream()
			.forEach((arrayInfo) -> {
				List<Integer> indices = arrayInfo.getIndices();
				Map<Integer, DataField> dataFields = arrayInfo.getDataFields();

				int min = Collections.min(indices);
				int max = Collections.max(indices);

				List<DataField> elements = new ArrayList<>(max + 1);
				for(int i = 0; i <= max; i++){
					elements.add(dataFields.get(i));
				}

				arrayInfoElements.put(arrayInfo, elements);

				(dataFields.values()).stream()
					.forEach((dataField) -> fieldArrayInfos.put(dataField, arrayInfo));
			});

		ListMultimap<String, TokenizedString> tfTokens = ArrayListMultimap.create();

		Collection<? extends Map.Entry<String, FieldInfo>> entries = fieldInfos.entrySet();
		for(Map.Entry<String, FieldInfo> entry : entries){
			String name = entry.getKey();
			FieldInfo fieldInfo = entry.getValue();

			Field<?> field = fieldInfo.getField();

			DataType dataType = field.requireDataType();
			OpType opType = field.requireOpType();

			fieldInfo.updateCount(countingActiveFieldFinder.getCount(name));

			switch(opType){
				case CONTINUOUS:
					{
						switch(dataType){
							// XXX
							case INTEGER:
								// Falls through
							case FLOAT:
							case DOUBLE:
								Encoder encoder = FpPrimitiveEncoder.create(fieldInfo, fieldArrayInfos);

								if(encoder instanceof ArrayFpPrimitiveEncoder){
									ArrayFpPrimitiveEncoder arrayFpPrimitiveEncoder = (ArrayFpPrimitiveEncoder)encoder;

									ArrayInfo arrayInfo = arrayFpPrimitiveEncoder.getArrayInfo();

									List<DataField> elements = arrayInfoElements.get(arrayInfo);

									arrayFpPrimitiveEncoder
										.setElements(elements);
								} else

								if(encoder instanceof TermFrequencyEncoder){
									TermFrequencyEncoder termFrequencyEncoder = (TermFrequencyEncoder)encoder;

									FunctionInvocation.Tf tf = termFrequencyEncoder.getTf(fieldInfo);

									List<TokenizedString> tokens = tfTokens.get(tf.getTextField());

									int index = tokens.indexOf(tf.getTermTokens());
									if(index < 0){
										index = tokens.size();

										tokens.add(tf.getTermTokens());
									}

									termFrequencyEncoder
										.setIndex(index)
										.setVocabulary(tokens);
								} else

								{
									// XXX
									if(dataType == DataType.INTEGER){
										encoder = null;
									}
								}

								fieldInfo.setEncoder(encoder);
								break;
							default:
								break;
						}
					}
					break;
				case CATEGORICAL:
					{
						Set<?> values = discreteFieldValues.get(name);
						if(values != null && !values.isEmpty()){
							Encoder encoder = OrdinalEncoder.create(fieldInfo, values);

							fieldInfo.setEncoder(encoder);
						}
					}
					break;
				default:
					break;
			}
		}

		return fieldInfos;
	}

	static
	public void ensureTextIndexFields(FieldInfo fieldInfo, TermFrequencyEncoder encoder, TranslationContext context){
		JDefinedClass owner = context.getOwner(JavaModel.class);

		FunctionInvocation.Tf tf = encoder.getTf(fieldInfo);

		TextIndex textIndex = tf.getTextIndex();
		String name = tf.getTextField();

		String textIndexName = IdentifierUtil.create("textIndex", textIndex, name);

		JFieldVar textIndexVar = (owner.fields()).get(textIndexName);
		if(textIndexVar == null){
			JResourceInitializerFactory resourceInitializerFactory = JResourceInitializerFactory.getInstance();

			JResourceInitializer resourceInitializer = resourceInitializerFactory.newResourceInitializer(IdentifierUtil.create(TextIndex.class.getSimpleName(), textIndex), context);

			TextIndex localTextIndex = TextIndexUtil.toLocalTextIndex(textIndex, name);

			textIndexVar = owner.field(Modifiers.PRIVATE_STATIC_FINAL, context.ref(TextIndex.class), textIndexName, PMMLObjectUtil.createObject(localTextIndex, context));

			TokenizedString[] terms = (encoder.getVocabulary()).stream()
				.toArray(TokenizedString[]::new);

			JFieldVar termsVar = resourceInitializer.initTokenizedStringArray(IdentifierUtil.create("terms", textIndex, name), terms);
		}
	}

	static
	private OperableRef ensureOperable(TreeModel treeModel, HasFieldReference<?> hasFieldReference, List<Node> dependentNodes, FieldInfoMap fieldInfos, TranslationContext context){
		FieldInfo fieldInfo = fieldInfos.require(hasFieldReference);

		Function<JMethod, Boolean> function = new Function<JMethod, Boolean>(){

			@Override
			public Boolean apply(JMethod method){
				JType type = method.type();

				if(type.isReference()){
					return true;
				}

				TreeModel.MissingValueStrategy missingValueStrategy = treeModel.getMissingValueStrategy();
				switch(missingValueStrategy){
					case NONE:
						break;
					case NULL_PREDICTION:
						{
							// The missing value check compares the value against itself
							switch(type.name()){
								case "float":
								case "double":
									return true;
								default:
									break;
							}
						}
						break;
					default:
						throw new UnsupportedAttributeException(treeModel, missingValueStrategy);
				}

				return usesField(dependentNodes, hasFieldReference.requireField());
			}
		};

		return context.ensureOperable(fieldInfo, function);
	}

	static
	private JFieldVar initScoresVar(TreeModel treeModel, NodeScoreManager scoreManager, TranslationContext context){
		Number[] values = scoreManager.getValues();

		if(JResourceInitializerFactory.isEnabled(values.length)){
			JResourceInitializerFactory resourceInitializerFactory = JResourceInitializerFactory.getInstance();

			JResourceInitializer resourceInitializer = resourceInitializerFactory.newResourceInitializer(IdentifierUtil.create(TreeModel.class.getSimpleName(), treeModel), context);

			return resourceInitializer.initNumberArray(scoreManager.getName(), ModelTranslator.getJavaType(treeModel), values);
		}

		JDefinedClass owner = context.getOwner();

		scoreManager.initArrayVar(owner);
		scoreManager.initArray();

		return scoreManager.getArrayVar();
	}

	static
	private JFieldVar initScoresVar(TreeModel treeModel, ListArraySetManager scoreManager, int length, TranslationContext context){
		Number[][] values = scoreManager.getValues();

		if(JResourceInitializerFactory.isEnabled(values.length * length)){
			JResourceInitializerFactory resourceInitializerFactory = JResourceInitializerFactory.getInstance();

			JResourceInitializer resourceInitializer = resourceInitializerFactory.newResourceInitializer(IdentifierUtil.create(TreeModel.class.getSimpleName(), treeModel), context);

			return resourceInitializer.initNumberMatrix(scoreManager.getName(), ModelTranslator.getJavaType(treeModel), values, length);
		}

		JDefinedClass owner = context.getOwner();

		scoreManager.initArrayVar(owner);
		scoreManager.initArray();

		return scoreManager.getArrayVar();
	}

	static
	private NodeScope createBranch(JExpression testExpr, TranslationContext context){
		NodeScope scope = (NodeScope)context.ensureOpenScope();

		JBlock block = scope.getBlock();

		JIfStatement ifStatement = new JIfStatement(testExpr);

		block.add(ifStatement);

		return new NodeScope(ifStatement);
	}

	static
	private boolean isComplementary(Predicate left, Predicate right){

		if((left instanceof SimplePredicate) && (right instanceof SimplePredicate)){
			SimplePredicate leftPredicate = (SimplePredicate)left;
			SimplePredicate rightPredicate = (SimplePredicate)right;

			if(!Objects.equals(leftPredicate.requireField(), rightPredicate.requireField())){
				return false;
			}

			SimplePredicate.Operator leftOperator = leftPredicate.requireOperator();
			SimplePredicate.Operator rightOperator = rightPredicate.requireOperator();

			switch(leftOperator){
				case EQUAL:
				case NOT_EQUAL:
				case LESS_THAN:
				case LESS_OR_EQUAL:
				case GREATER_THAN:
				case GREATER_OR_EQUAL:
					{
						if(negate(leftOperator) != rightOperator){
							return false;
						}
					}
					break;
				default:
					return false;
			}

			return Objects.equals(leftPredicate.requireValue(), rightPredicate.requireValue());
		} else

		{
			return false;
		}
	}

	static
	private SimplePredicate.Operator negate(SimplePredicate.Operator operator){

		switch(operator){
			case EQUAL:
				return SimplePredicate.Operator.NOT_EQUAL;
			case NOT_EQUAL:
				return SimplePredicate.Operator.EQUAL;
			case LESS_THAN:
				return SimplePredicate.Operator.GREATER_OR_EQUAL;
			case LESS_OR_EQUAL:
				return SimplePredicate.Operator.GREATER_THAN;
			case GREATER_THAN:
				return SimplePredicate.Operator.LESS_OR_EQUAL;
			case GREATER_OR_EQUAL:
				return SimplePredicate.Operator.LESS_THAN;
			default:
				throw new IllegalArgumentException();
		}
	}

	static
	private List<Node> collectCaseNodes(List<Node> nodes){
		List<Node> result = new ArrayList<>();

		String name = null;

		Set<Object> values = new HashSet<>();

		for(Node node : nodes){
			Predicate predicate = node.requirePredicate();

			if(predicate instanceof SimplePredicate){
				SimplePredicate simplePredicate = (SimplePredicate)predicate;

				if(simplePredicate.requireOperator() != SimplePredicate.Operator.EQUAL){
					break;
				} // End if

				if(name == null){
					name = simplePredicate.requireField();
				} else

				if(!Objects.equals(name, simplePredicate.requireField())){
					break;
				} // End if

				if(!values.add(simplePredicate.requireValue())){
					break;
				}

				result.add(node);
			} else

			{
				break;
			}
		}

		return result;
	}

	static
	private List<Node> collectDependentNodes(Node node, List<Node> siblings){

		if(node.hasNodes()){
			List<Node> children = node.getNodes();

			if(!siblings.isEmpty()){
				return Streams.concat(children.stream(), siblings.stream())
					.collect(Collectors.toList());
			}

			return children;
		}

		return siblings;
	}

	static
	private boolean usesField(Collection<Node> nodes, String fieldName){

		for(Node node : nodes){

			if(usesField(node, fieldName)){
				return true;
			}
		}

		return false;
	}

	static
	private boolean usesField(Node node, String fieldName){
		Predicate predicate = node.requirePredicate();

		if(predicate instanceof HasFieldReference){
			HasFieldReference<?> hasFieldReference = (HasFieldReference<?>)predicate;

			if(Objects.equals(hasFieldReference.requireField(), fieldName)){
				return true;
			}
		} // End if

		if(node.hasNodes()){
			return usesField(node.getNodes(), fieldName);
		}

		return false;
	}

	static
	public enum NodeType {
		SCORE,
		SCORE_DISTRIBUTION,
	}
}