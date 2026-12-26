# Language File Expansion

Current en_us.json has the creative tab and two entities.

Next: generate entries for all 657 blocks/items and 267 entities from the identifiers list.

Example generator pattern:
```python
for ident in blocks:
    key = f"block.corecraft.{ident.replace('cc:', '')}"
    print(f'"{key}": "{ident}",')
```
