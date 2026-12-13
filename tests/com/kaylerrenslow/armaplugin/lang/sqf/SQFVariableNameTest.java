package com.kaylerrenslow.armaplugin.lang.sqf;

import org.junit.Test;

import java.util.HashSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * SQF variable names are case-insensitive, so {@link SQFVariableName}'s
 * equals/hashCode contract must hold across casings.
 */
public class SQFVariableNameTest {

	@Test
	public void equalsAndHashCode_areCaseInsensitive() {
		SQFVariableName a = new SQFVariableName("_Foo");
		SQFVariableName b = new SQFVariableName("_fOO");
		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());

		HashSet<SQFVariableName> set = new HashSet<>();
		set.add(a);
		assertTrue(set.contains(b));
	}
}
