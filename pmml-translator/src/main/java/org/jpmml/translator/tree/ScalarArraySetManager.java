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

import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JType;
import org.jpmml.translator.ArraySetManager;
import org.jpmml.translator.TranslationContext;

abstract
class ScalarArraySetManager<E> extends ArraySetManager<E> implements Scorer<E> {

	ScalarArraySetManager(JType componentType, String name){
		super(componentType, name);
	}

	@Override
	public void yield(E score, TranslationContext context){
		context._return(createIndexExpression(score));
	}

	@Override
	public void yieldIf(JExpression expression, E score, TranslationContext context){
		context._returnIf(expression, createIndexExpression(score));
	}

	public JExpression createIndexExpression(E score){

		if(score == null){
			return ScalarArraySetManager.RESULT_MISSING;
		}

		return JExpr.lit(getOrInsert(score));
	}

	public static final JExpression RESULT_MISSING = JExpr.lit(-1);
}