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

import java.lang.reflect.Field;

import org.dmg.pmml.PMMLObject;
import org.dmg.pmml.tree.Node;
import org.jpmml.translator.Template;

public class NodeTemplate extends Template {

	public NodeTemplate(Class<? extends Node> clazz){
		super(clazz);
	}

	@Override
	public Object getSetterMethodValue(Field setterMethodField, PMMLObject object){
		Object value = super.getSetterMethodValue(setterMethodField, object);

		// Node@defaultChild may hold a resolved Node element
		if(value instanceof Node){
			Node node = (Node)value;

			return node.requireId();
		}

		return value;
	}
}
