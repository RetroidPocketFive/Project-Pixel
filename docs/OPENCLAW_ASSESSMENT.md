# OpenClaw assessment for Project Pixel

OpenClaw is worth evaluating as an optional agent/automation component, but it should not automatically become the foundation of Pixel.

## Possible role

OpenClaw may provide an existing agent runtime, tool orchestration and integrations. Pixel could potentially connect to it as an optional service while retaining its own Android interface, local memory and offline model path.

## Main concern

OpenClaw is generally oriented toward a separately running service/host environment, not a lightweight native Android application. Running it on a separate computer or server may provide capabilities, but it introduces network dependency, setup, maintenance and security considerations.

## Recommended experiment

1. Evaluate the current OpenClaw project documentation and supported deployment methods.
2. Confirm whether it can run on a modest separate host.
3. Test a narrow, non-sensitive task.
4. Assess authentication, permissions, audit logs, prompt-injection defences and third-party extension risks.
5. Only then design a connector from Pixel to OpenClaw.

## Architectural rule

Pixel must still work without OpenClaw. Any external agent connection should be optional, explicitly enabled and limited to narrowly scoped tools. Do not expose unrestricted shell, filesystem or device access to a remote agent.

## Status

No OpenClaw dependency or connector is included in this starter project. Re-check the upstream project's current documentation, licensing and security advisories before adopting it.
