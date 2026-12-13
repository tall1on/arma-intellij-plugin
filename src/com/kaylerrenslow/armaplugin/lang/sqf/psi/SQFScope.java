package com.kaylerrenslow.armaplugin.lang.sqf.psi;

import com.intellij.extapi.psi.ASTWrapperPsiElement;
import com.intellij.lang.ASTNode;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.util.PsiTreeUtil;
import com.kaylerrenslow.armaplugin.lang.PsiUtil;
import com.kaylerrenslow.armaplugin.lang.sqf.SQFVariableName;
import com.kaylerrenslow.armaplugin.lang.sqf.psi.reference.SQFVariableInStringReference;
import com.kaylerrenslow.armaplugin.lang.sqf.psi.reference.SQFVariableReference;
import com.kaylerrenslow.armaplugin.lang.sqf.syntax.CommandDescriptorCluster;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * @author Kayler
 * @since 05/23/2017
 */
public abstract class SQFScope extends ASTWrapperPsiElement implements SQFSyntaxNode {

	public SQFScope(@NotNull ASTNode node) {
		super(node);
	}

	/**
	 * @return a list of {@link SQFStatement} instances that are direct children of this scope
	 */
	@NotNull
	public List<SQFStatement> getChildStatements() {
		List<SQFStatement> statements = new ArrayList<>();
		iterateStatements(statement -> {
			statements.add(statement);
		});
		return statements;
	}


	/**
	 * A way to iterate child {@link SQFStatement} without needing to allocate a list/array
	 *
	 * @param callback a callback that passes in a {@link SQFStatement}.
	 */
	public void iterateStatements(@NotNull Consumer<SQFStatement> callback) {
		List<SQFStatement> statements = new ArrayList<>();
		for (PsiElement element : getChildren()) {
			if (!(element instanceof SQFStatement)) {
				continue;
			}
			callback.accept((SQFStatement) element);
		}
	}

	@NotNull
	public String getTextNoNewlines() {
		return getText().replaceAll("\n", " ");
	}

	@NotNull
	@Override
	public Object accept(@NotNull SQFSyntaxVisitor visitor, @NotNull CommandDescriptorCluster cluster) {
		return visitor.visit(this, cluster);
	}

	@NotNull
	public static List<SQFVariableReference> getVariableReferencesFor(@NotNull SQFVariable variable) {
		List<SQFVariableReference> vars = new ArrayList<>();
		PsiFile file = variable.getContainingFile();
		if (file == null) {
			throw new IllegalArgumentException("variable doesn't have a containing file");
		}
		SQFScope fileScope = getContainingScope(file);

		// SQF variable names are not case sensitive, so matching is done with
		// SQFVariableName.nameEquals (equalsIgnoreCase) throughout.
		List<SQFVariable> candidates = new ArrayList<>();
		List<SQFString> stringTargets = new ArrayList<>();
		PsiUtil.traverseBreadthFirstSearch(fileScope.getNode(), astNode -> {
			PsiElement nodeAsPsi = astNode.getPsi();
			if (nodeAsPsi instanceof SQFVariable) {
				SQFVariable sqfVariable = (SQFVariable) nodeAsPsi;
				if (SQFVariableName.nameEquals(sqfVariable.getVarName(), variable.getVarName())) {
					candidates.add(sqfVariable);
				}
			} else if (nodeAsPsi instanceof SQFString) {
				SQFString string = (SQFString) nodeAsPsi;
				if (SQFVariableName.nameEquals(string.getNonQuoteText(), variable.getVarName())) {
					stringTargets.add(string);
				}
			}
			return false;
		});

		List<SQFVariable> varTargets = new ArrayList<>();
		if (variable.isLocal()) {
			// Local variables are scope aware: only occurrences that resolve to
			// the same declaration belong together. This keeps a variable
			// shadowed by `private` in a nested block (e.g. a for-loop init or
			// a spawn block) from being renamed/resolved together with the
			// outer variable of the same name. Occurrences with no visible
			// declaration (e.g. magic variables like _x) fall back to being
			// grouped together by name, as before.
			Object resolution = resolveDeclarationScope(variable);
			for (SQFVariable candidate : candidates) {
				if (resolveDeclarationScope(candidate) == resolution) {
					varTargets.add(candidate);
				}
			}
		} else {
			// Global variables live in the file/module namespace, not in a block scope
			for (SQFVariable candidate : candidates) {
				if (!candidate.isLocal()) {
					varTargets.add(candidate);
				}
			}
		}

		if (!varTargets.isEmpty()) {
			vars.add(new SQFVariableReference.IdentifierReference(variable, varTargets));
		}
		if (!stringTargets.isEmpty()) {
			vars.add(new SQFVariableReference.StringReference(variable, stringTargets));
		}
		return vars;
	}

	/**
	 * Finds the scope that the given local variable occurrence resolves to: the
	 * innermost enclosing scope containing a preceding assignment of the same
	 * name, or the enclosing {@code for} loop statement when the name is
	 * declared in the loop's init code (visible to condition/step/body).
	 *
	 * @return the resolving {@link SQFScope} or for-loop {@link SQFStatement},
	 * or null when no declaration is visible (grouped by name as a fallback)
	 */
	@Nullable
	private static Object resolveDeclarationScope(@NotNull SQFVariable occurrence) {
		SQFStatement forStatement = null;
		SQFForLoopHelperStatement forHelper = null;
		for (PsiElement p = occurrence.getParent(); p != null; p = p.getParent()) {
			if (p instanceof SQFStatement) {
				SQFForLoopHelperStatement helper = ((SQFStatement) p).getForLoopStatement();
				if (helper != null) {
					forStatement = (SQFStatement) p;
					forHelper = helper;
					break;
				}
			}
		}

		boolean inForInit = forHelper != null &&
				PsiTreeUtil.isAncestor(forHelper.getInitCode().getNode().getPsi(), occurrence, false);
		if (inForInit && isAssignmentDefinition(occurrence)) {
			return forStatement;
		}
		// A non-private assignment in the condition/step/body to a variable
		// declared in the init code assigns the loop variable itself
		SQFAssignmentStatement assignment = assignmentOf(occurrence);
		if (forHelper != null && !inForInit && assignment != null && !assignment.isPrivate()
				&& definesInForInit(forHelper, occurrence)) {
			return forStatement;
		}

		for (SQFScope scope : scopeChain(occurrence)) {
			if (definesNameBefore(scope, occurrence, true)) {
				return scope;
			}
			if (forHelper != null && !inForInit && definesInForInit(forHelper, occurrence)) {
				return forStatement;
			}
			if (definesNameBefore(scope, occurrence, false)) {
				return scope;
			}
		}
		return null;
	}

	@NotNull
	private static List<SQFScope> scopeChain(@NotNull PsiElement element) {
		List<SQFScope> chain = new ArrayList<>();
		for (PsiElement p = element.getParent(); p != null; p = p.getParent()) {
			if (p instanceof SQFScope) {
				chain.add((SQFScope) p);
			}
		}
		return chain;
	}

	@Nullable
	private static SQFScope innermostScopeOf(@NotNull PsiElement element) {
		for (PsiElement p = element.getParent(); p != null; p = p.getParent()) {
			if (p instanceof SQFScope) {
				return (SQFScope) p;
			}
		}
		return null;
	}

	/**
	 * @param privateOnly when true, only assignments declared with {@code private} count
	 * @return true if the given scope contains an assignment of the same name
	 * (case insensitive) at or before the given occurrence, where the
	 * assignment belongs directly to this scope (not a nested scope)
	 */
	private static boolean definesNameBefore(@NotNull SQFScope scope, @NotNull SQFVariable occurrence, boolean privateOnly) {
		for (SQFStatement statement : scope.getChildStatements()) {
			if (!(statement instanceof SQFAssignmentStatement)) {
				continue;
			}
			SQFAssignmentStatement assignment = (SQFAssignmentStatement) statement;
			SQFVariable lhs = assignmentLhs(assignment);
			if (lhs != null
					&& (!privateOnly || assignment.isPrivate())
					&& SQFVariableName.nameEquals(lhs.getVarName(), occurrence.getVarName())
					&& lhs.getTextOffset() <= occurrence.getTextOffset()
					&& innermostScopeOf(lhs) == scope) {
				return true;
			}
		}
		return false;
	}

	private static boolean definesInForInit(@NotNull SQFForLoopHelperStatement forHelper, @NotNull SQFVariable occurrence) {
		SQFCodeBlock initBlock = forHelper.getInitCode().getBlock();
		if (initBlock == null) {
			initBlock = PsiTreeUtil.findChildOfType(forHelper.getInitCode().getNode().getPsi(), SQFCodeBlock.class);
		}
		if (initBlock == null) {
			return false;
		}
		SQFLocalScope initScope = initBlock.getScope();
		return initScope != null && definesNameBefore(initScope, occurrence, false);
	}

	private static boolean isAssignmentDefinition(@NotNull SQFVariable variable) {
		SQFAssignmentStatement assignment = assignmentOf(variable);
		return assignment != null && assignmentLhs(assignment) == variable;
	}

	@Nullable
	private static SQFAssignmentStatement assignmentOf(@NotNull SQFVariable variable) {
		for (PsiElement p = variable.getParent(); p != null; p = p.getParent()) {
			if (p instanceof SQFAssignmentStatement) {
				return (SQFAssignmentStatement) p;
			}
		}
		return null;
	}

	@Nullable
	private static SQFVariable assignmentLhs(@NotNull SQFAssignmentStatement assignment) {
		try {
			return assignment.getVar();
		} catch (RuntimeException e) {
			return null;
		}
	}

	@NotNull
	public static List<SQFVariableInStringReference> getVariableReferencesFor(@NotNull SQFString string) {
		List<SQFVariableInStringReference> vars = new ArrayList<>();
		PsiFile file = string.getContainingFile();
		if (file == null) {
			throw new IllegalArgumentException("string doesn't have a containing file");
		}
		String varName = string.getNonQuoteText();
		SQFScope fileScope = getContainingScope(file);

		List<SQFVariable> varTargets = new ArrayList<>();

		PsiUtil.traverseBreadthFirstSearch(fileScope.getNode(), astNode -> {
			PsiElement nodeAsPsi = astNode.getPsi();
			if (!(nodeAsPsi instanceof SQFVariable)) {
				return false;
			}
			SQFVariable sqfVariable = (SQFVariable) nodeAsPsi;
			if (SQFVariableName.nameEquals(sqfVariable.getVarName(), varName)) {
				varTargets.add(sqfVariable);
			} else {
				return false;
			}

			return false;
		});

		if (!varTargets.isEmpty()) {
			vars.add(new SQFVariableInStringReference(string, varTargets));
		}
		return vars;
	}


	/**
	 * Gets the {@link SQFScope} for the given PsiElement. If the given element is an {@link SQFScope} instance,
	 * the first scope containing that scope will be returned.
	 * <p>
	 * If element is {@link SQFFileScope}, element will be returned and cast to {@link SQFScope};
	 * <p>
	 * If element is an {@link SQFFile}, the file's {@link SQFFileScope} will be returned
	 *
	 * @param element where to get the containing scope from
	 * @return the containing scope
	 * @throws IllegalArgumentException when element isn't in an {@link SQFFile}
	 */
	@NotNull
	public static SQFScope getContainingScope(@NotNull PsiElement element) {
		if (element instanceof SQFFile) {
			SQFFileScope fileScope = ((SQFFile) element).findChildByClass(SQFFileScope.class);
			if (fileScope == null) {
				throw new IllegalStateException("no SQFFileScope for file " + element);
			}
			return fileScope;
		}
		if (element instanceof PsiFile) {
			throw new IllegalArgumentException("element is a PsiFile, but not an SQFFile");
		}
		if (element instanceof SQFFileScope) {
			return (SQFScope) element;
		}
		PsiFile file = element.getContainingFile();
		if (!(file instanceof SQFFile)) {
			throw new IllegalArgumentException("element isn't in an SQF file");
		}
		PsiElement cursor = element;
		while (cursor != null) {
			cursor = cursor.getParent();
			if (cursor instanceof SQFScope) { //will also cover file scope
				return (SQFScope) cursor;
			}
		}
		SQFFileScope fileScope = ((SQFFile) file).findChildByClass(SQFFileScope.class);
		if (fileScope == null) {
			throw new IllegalStateException("no SQFFileScope for file " + file);
		}
		return fileScope;
	}

}
