package com.kaylerrenslow.armaplugin.lang.sqf.psi;

import org.jetbrains.annotations.NotNull;

/**
 * Represents an SQF {@code for [{init}, {condition}, {step}] do {body}} loop.
 * The init, condition, and step code expressions plus the body share one
 * logical scope: variables declared (e.g. with {@code private}) in the init
 * code are visible to the condition, step, and body, but not after the loop.
 *
 * @author Kayler
 * @since 09/18/2017
 */
public class SQFForLoopHelperStatement extends SQFHelperStatement implements SQFControlStructure, SQFLoopStatement {

	@NotNull
	private final SQFBlockOrExpression initCode;
	@NotNull
	private final SQFBlockOrExpression conditionCode;
	@NotNull
	private final SQFBlockOrExpression stepCode;
	@NotNull
	private final SQFBlockOrExpression body;

	public SQFForLoopHelperStatement(@NotNull SQFStatement statement,
									 @NotNull SQFBlockOrExpression initCode,
									 @NotNull SQFBlockOrExpression conditionCode,
									 @NotNull SQFBlockOrExpression stepCode,
									 @NotNull SQFBlockOrExpression body) {
		super(statement);
		this.initCode = initCode;
		this.conditionCode = conditionCode;
		this.stepCode = stepCode;
		this.body = body;
	}

	@NotNull
	public SQFBlockOrExpression getInitCode() {
		return initCode;
	}

	@NotNull
	public SQFBlockOrExpression getConditionCode() {
		return conditionCode;
	}

	@NotNull
	public SQFBlockOrExpression getStepCode() {
		return stepCode;
	}

	@NotNull
	public SQFBlockOrExpression getBody() {
		return body;
	}
}
