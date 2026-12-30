package dev.theosis.corecraft.entity;

import java.util.Set;

/**
 * Exposes the source-backed integer variant components used by Bedrock entity filters.
 * Implementations resolve root component values and active component-group overrides.
 */
public interface BedrockVariantSubject {
    Integer getBedrockVariant();

    Integer getBedrockSkinId();

    Integer getBedrockMarkVariant();
}

/**
 * Supplies source-backed Bedrock type-family membership to shared filter evaluation.
 */
interface BedrockFamilySubject {
    Set<String> getBedrockFamilies();
}
