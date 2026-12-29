package dev.theosis.corecraft.entity;

/**
 * Exposes the source-backed integer variant components used by Bedrock entity filters.
 * Implementations resolve root component values and active component-group overrides.
 */
public interface BedrockVariantSubject {
    Integer getBedrockVariant();

    Integer getBedrockSkinId();

    Integer getBedrockMarkVariant();
}
