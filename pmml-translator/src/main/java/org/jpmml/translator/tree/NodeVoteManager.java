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

import java.util.Objects;

import com.sun.codemodel.JExpression;
import com.sun.codemodel.JType;
import org.dmg.pmml.tree.Node;
import org.jpmml.translator.PMMLObjectUtil;
import org.jpmml.translator.TranslationContext;

public class NodeVoteManager extends ScalarArraySetManager<Object> {

	private TranslationContext context = null;


	public NodeVoteManager(TranslationContext context, JType componentType, String name){
		super(componentType, name);

		setContext(context);
	}

	@Override
	public Object prepare(Node node){
		return node.getScore();
	}

	@Override
	public JExpression createExpression(Object score){
		TranslationContext context = getContext();

		return PMMLObjectUtil.createExpression(score, context);
	}

	public TranslationContext getContext(){
		return this.context;
	}

	private void setContext(TranslationContext context){
		this.context = Objects.requireNonNull(context);
	}
}