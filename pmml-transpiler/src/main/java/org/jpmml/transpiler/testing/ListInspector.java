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

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.dmg.pmml.PMMLObject;
import org.dmg.pmml.VisitorAction;
import org.jpmml.model.MarkupException;
import org.jpmml.model.ReflectionUtil;
import org.jpmml.model.XPathUtil;
import org.jpmml.model.visitors.MarkupInspector;

public class ListInspector extends MarkupInspector<MarkupException> {

	@Override
	public VisitorAction visit(PMMLObject object){
		Class<? extends PMMLObject> clazz = object.getClass();

		List<Field> fields = ReflectionUtil.getFields(clazz);
		for(Field field : fields){
			Class<?> type = field.getType();

			if(!(List.class).isAssignableFrom(type)){
				continue;
			}

			List<?> list = ReflectionUtil.getFieldValue(field, object);
			if(list == null){
				continue;
			} // End if

			if(list instanceof ArrayList){
				continue;
			}

			Class<?> elementType = XPathUtil.getElementType(field);

			String message;

			if((PMMLObject.class).isAssignableFrom(elementType)){
				message = "List of elements " + XPathUtil.formatElementOrAttribute(clazz, field) + " is not mutable";
			} else

			{
				message = "List of mixed content " + XPathUtil.formatElement(clazz) + "/node() is not mutable";
			}

			report(new MarkupException(message, object){
			});
		}

		return super.visit(object);
	}
}
