# Drawable conventions
Switchly keeps ordinary UI icons structurally consistent so assets are easy to review, replace, and maintain.

## Standard 24dp icon
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="960"
    android:viewportHeight="960">
    <path
        android:pathData="..."
        android:fillColor="?attr/colorOnSurface" />
</vector>
```

For normal UI icons, only `android:pathData` should usually differ. Multi-part artwork may contain multiple `<path>` elements, but each path follows the same attribute order.

## Attribute order
Vector attributes:
1. `android:width`
2. `android:height`
3. `android:viewportWidth`
4. `android:viewportHeight`
5. optional vector-specific attributes such as `android:autoMirrored`

Path attributes:
1. `android:pathData`
2. `android:fillColor`
3. optional `android:strokeColor`
4. optional `android:strokeWidth`
5. optional line-cap/line-join attributes

Drawable XML files omit the XML declaration to match the established Android-resource style.

## Intentional exceptions
The standard template does not apply blindly to every asset:
- official brand icons preserve their intended colors;
- Quick Settings source icons may use a fixed monochrome fill because Android System UI renders them outside the app theme;
- widget icons may use widget-specific colors;
- blocker-only artwork may use a fixed white fill;
- stroked artwork may require transparent fills and stroke attributes;
- 20dp widget icons may retain their physical size while using the common `960 × 960` viewport;
- rectangular previews keep their own viewport and aspect ratio.

Do not retain an imported SVG viewport merely because the source asset used it. Convert ordinary 24dp UI icons to the shared viewport.

## Accessibility and semantics
- Decorative icons use `android:contentDescription="@null"`.
- Standalone icon buttons require a translated content description.
- Prefer an existing drawable when its meaning already matches the action.
- Do not duplicate the same Material Symbol under multiple names without a semantic reason.

## Validation
Run from the repository root:
```bash
python scripts/validate_vector_drawables.py
```

The validator checks XML validity, the standard viewport, XML declarations, attribute order, and known size exceptions.
