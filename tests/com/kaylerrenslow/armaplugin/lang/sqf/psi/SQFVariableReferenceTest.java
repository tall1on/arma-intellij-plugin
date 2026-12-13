package com.kaylerrenslow.armaplugin.lang.sqf.psi;

import com.intellij.psi.util.PsiTreeUtil;
import com.kaylerrenslow.armaplugin.lang.sqf.SQFFileType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests for variable references: case-insensitive rename of locals and
 * scope-aware resolution (for-loop init shadowing, spawn private).
 */
public class SQFVariableReferenceTest extends SQFSyntaxCheckerTestHelper {

	@NotNull
	private List<SQFVariable> variablesOf(@NotNull String text) {
		SQFFile file = (SQFFile) myFixture.configureByText(SQFFileType.INSTANCE, text);
		return new ArrayList<>(PsiTreeUtil.findChildrenOfType(file, SQFVariable.class));
	}

	public void testRenameLocalVariable_differentCaseUsages() {
		List<SQFVariable> vars = variablesOf("_foo = 1;\n_FOO = 2;\nhint _Foo;");
		assertEquals(3, vars.size());
		myFixture.renameElement(vars.get(0), "_bar");
		assertEquals("_bar = 1;\n_bar = 2;\nhint _bar;", myFixture.getFile().getText());
	}

	public void testForLoopPrivateShadowsOuterVariable() {
		List<SQFVariable> vars = variablesOf(
				"_i = 100;\nfor [{private _i = 0}, {_i < 5}, {_i = _i + 1}] do {};\nhint str _i;");
		// order: outer LHS, init LHS, condition, step LHS, step RHS, hint usage
		assertEquals(6, vars.size());
		SQFVariable outerLhs = vars.get(0);
		SQFVariable initLhs = vars.get(1);
		SQFVariable conditionUsage = vars.get(2);
		SQFVariable hintUsage = vars.get(5);

		assertTrue("condition _i should reference the private loop _i",
				conditionUsage.getReferences()[0].isReferenceTo(initLhs));
		assertFalse("hint _i after the loop should reference the outer _i, not the loop's private _i",
				hintUsage.getReferences()[0].isReferenceTo(initLhs));
		assertTrue("hint _i after the loop should reference the outer _i",
				hintUsage.getReferences()[0].isReferenceTo(outerLhs));
	}

	public void testSpawnPrivateShadowsOuterVariable() {
		List<SQFVariable> vars = variablesOf(
				"_x = 1;\n[] spawn { private _x = 2; hint _x; };\nhint _x;");
		// order: outer LHS, private LHS, inner usage, outer usage
		assertEquals(4, vars.size());
		SQFVariable outerLhs = vars.get(0);
		SQFVariable privateLhs = vars.get(1);
		SQFVariable innerUsage = vars.get(2);
		SQFVariable outerUsage = vars.get(3);

		assertTrue("inner _x should reference the spawned private _x",
				innerUsage.getReferences()[0].isReferenceTo(privateLhs));
		assertFalse("inner _x should not reference the outer _x",
				innerUsage.getReferences()[0].isReferenceTo(outerLhs));
		assertTrue("outer _x should reference the outer _x",
				outerUsage.getReferences()[0].isReferenceTo(outerLhs));
		assertFalse("outer _x should not reference the spawned private _x",
				outerUsage.getReferences()[0].isReferenceTo(privateLhs));
	}

	public void testForLoopStatementRecognized() {
		SQFFile file = (SQFFile) myFixture.configureByText(SQFFileType.INSTANCE,
				"for [{_i = 0}, {_i < 5}, {_i = _i + 1}] do {};");
		SQFStatement statement = file.getFileScope().getChildStatements().get(0);
		assertNotNull("for loop statement should be recognized", statement.getForLoopStatement());
		assertTrue(statement.getControlStructure() instanceof SQFForLoopHelperStatement);
	}
}
