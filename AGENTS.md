# Repository instructions

## Compatibility-first policy

Backward compatibility is a strict engineering requirement, not merely a preference.

- Follow [API conventions](docs/api-conventions.md), including the backward compatibility policy for published API modules.
- Follow the [wire protocol conventions](docs/protocol.md) whenever modifying RPC services, serialized payloads, Redis messages or shared network data.
- Always challenge the necessity of a breaking change, even when explicitly requested or authorized by a maintainer.
- Do not interpret a request to refactor, simplify, replace, rename or remove functionality as permission to break compatibility.
- Independently investigate whether the same objective can be achieved without breaking existing consumers.
- Prefer deprecations, compatibility overloads, synthetic shims, adapters, delegation, versioned contracts or other compatibility-preserving mechanisms.
- Additional implementation effort, cleaner code, reduced maintenance overhead or architectural preferences alone are not sufficient justification for breaking compatibility.
- Do not assume that consumers can simply update, recompile or migrate alongside surf-core.
- Consider compatibility during implementation, not as a separate migration or follow-up task.
- If a breaking change appears unavoidable, stop before implementing it and explain:
  - Why the change is necessary.
  - Which consumers and contracts would be affected.
  - Which compatibility-preserving alternatives were investigated.
  - Why each alternative is insufficient.
  - How the impact could be minimized.
- Only proceed with a breaking change after presenting this analysis and receiving renewed, explicit maintainer approval for that specific incompatibility.

These requirements apply even when the original task explicitly requests a breaking change. The burden of proof is on the proposed breaking change, not on preserving compatibility.

Internal implementation modules may be freely refactored without compatibility shims, provided that public API and wire compatibility are preserved.
