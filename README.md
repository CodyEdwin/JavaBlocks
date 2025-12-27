# JavaBlocks

A comprehensive pure-Java game engine and creation suite built on top of LibGDX. JavaBlocks combines a Godot-style node-based scene graph with Entity-Component-System (ECS) architecture to provide an intuitive yet performant game development experience.

## Overview

JavaBlocks is designed from the ground up to offer Java developers a modern, powerful game engine that leverages the full capabilities of the Java ecosystem. By combining the flexibility of node-based scene composition with the performance benefits of ECS patterns, JavaBlocks provides the best of both worlds for game developers.

The engine includes a full-featured integrated development environment called JavaBlocks Studio, enabling artists, designers, and developers to create complete games entirely within the Java ecosystem. Whether you are building 2D platformers, 3D action games, or interactive simulations, JavaBlocks provides the tools and infrastructure needed to bring your vision to life.

## Key Features

### Hybrid Architecture

JavaBlocks implements a unique hybrid architecture that merges the intuitive parent-child hierarchy of node-based systems with the data-oriented design principles of ECS. Nodes in JavaBlocks serve as containers for Components, which encapsulate both data and behavior. This approach allows for flexible scene composition while maintaining clean separation of concerns and enabling powerful patterns for game object management.

The scene graph supports dynamic reorganization at runtime, allowing games to spawn, destroy, and restructure game objects fluidly. Components can communicate through a signal-based event system, enabling decoupled interactions between different parts of your game world. This architecture scales well from simple prototypes to complex commercial productions.

### Rendering System

The built-in rendering system leverages LibGDX's advanced 3D rendering capabilities while providing convenient abstractions for common tasks. Support for PBR (Physically Based Rendering) materials enables realistic visual output, while the particle system allows for dynamic effects like fire, smoke, explosions, and magical phenomena. Post-processing effects including bloom, depth of field, and color grading help polish your game's visual presentation.

Lighting is fully integrated with support for point lights, spot lights, and directional lights. Shadow mapping provides realistic shadow casting, and the light component system makes it easy to configure and animate lights within your scenes. The rendering pipeline is designed to be extensible, allowing custom shaders and rendering techniques when the built-in options are insufficient.

### Physics Engine

Physics simulation is handled through LibGDX's integrated physics engines, supporting both 2D and 3D physics. The component-based physics system allows you to attach collision shapes, rigid bodies, and joint constraints to any node in your scene. Joint systems enable the creation of complex mechanical systems, from simple door hinges to sophisticated vehicle simulations.

Ray casting and collision detection APIs provide the building blocks for gameplay mechanics like line-of-sight checks, projectile trajectories, and interaction systems. The physics system integrates seamlessly with the scene graph, so physical objects move naturally with their parent nodes while maintaining accurate simulation.

### Audio System

JavaBlocks includes a complete audio engine based on LibGDX's audio capabilities. The sound component supports 3D positional audio, allowing sounds to be placed in 3D space and heard with appropriate volume and panning based on the listener's position. Music playback includes crossfading and sequencing capabilities for dynamic soundtracks.

The audio mixer provides fine-grained control over volume, pitch, and effects for each sound source. Audio buses allow you to group sounds for global adjustments, such as lowering all music during dialogue or applying effects to all sound effects simultaneously. The system supports loading audio in common formats and provides efficient streaming for long audio files.

### Visual Editor

JavaBlocks Studio provides a professional-grade integrated development environment for creating games with JavaBlocks. The scene hierarchy view displays your entire scene as an editable tree structure, making it easy to understand and manipulate complex scenes. The property inspector shows all components and their properties for selected nodes, enabling precise configuration of game objects.

The viewport provides real-time preview of your game as you edit, with optional Gizmo tools for transforming nodes through direct manipulation. The editor supports multiple simultaneous viewports for different perspectives or preview modes. Undo and redo capabilities ensure you can experiment freely without fear of losing work.

Asset management is integrated directly into the editor, with support for importing textures, models, audio files, and other resources. The asset browser provides quick access to all resources in your project, with search and filtering capabilities for large projects. Prefab support allows you to save node configurations as reusable templates.

### Networking System

Built-in networking support enables multiplayer games and connected experiences. The replication system automatically synchronizes game state across clients, handling the complexity of network consistency for you. Message passing APIs allow custom network communication for gameplay events that require server validation or client-specific logic.

The networking stack includes support for different topologies including client-server and peer-to-peer configurations. Latency compensation techniques help provide smooth gameplay even on challenging network conditions. Steam integration is available for desktop builds, enabling features like matchmaking and cloud saves.

### Plugin System

JavaBlocks features a comprehensive plugin system that allows third-party developers to extend the engine's capabilities. The plugin API provides access to core engine systems, enabling plugins to add new component types, custom editors, import/export pipeline extensions, and entirely new runtime features.

Plugins can modify editor behavior through menu extensions and custom editor panels. The asset pipeline is extensible, allowing plugins to add support for new file formats or implement custom processing during asset import. Runtime plugins can add new gameplay systems that integrate seamlessly with existing components.

## Project Structure

The JavaBlocks project is organized as a Gradle multi-module build, enabling separate compilation and packaging of different engine components. The main modules are organized to separate core engine functionality from platform-specific code and editor tools.

The core module contains the fundamental building blocks of the engine, including the node and component base classes, scene management, and core systems for rendering, physics, audio, and input. This module has no dependencies on editor code or platform-specific implementations, making it suitable for embedding in other Java applications.

The desktop, android, and other platform modules provide the launchers and platform-specific implementations needed to run JavaBlocks games on different targets. These modules handle window management, input handling, and platform integrations while relying on the core module for game logic.

The editor module contains JavaBlocks Studio, the visual development environment. This module depends on both the core module and platform modules to provide editing capabilities that mirror runtime behavior. The editor module is not included in shipped games, keeping distribution sizes minimal.

The assets module provides shared asset definitions and pipeline implementations used by both the editor and runtime. This includes material definitions, particle configurations, and other assets that need to be understood by both editing and runtime systems.

The plugins module provides the foundation for extensibility, including the plugin API, plugin management, and infrastructure for plugin discovery and loading. Third-party plugins can extend the engine without modifying engine source code.

The server module contains dedicated server implementations for multiplayer games and authoritative gameplay modes. This module is optimized for headless operation and can be deployed on server hosting platforms.

## Building the Project

JavaBlocks uses Gradle for build management, providing a consistent build experience across all platforms and operating systems. The project requires Java 17 or later and Gradle 8.0 or later. These prerequisites must be installed and configured before attempting to build.

To build the entire project, navigate to the project root directory and execute the Gradle wrapper script appropriate for your operating system. On Linux and macOS, use `./gradlew build` to compile all modules and run tests. On Windows, use `gradlew.bat build` instead. The build process will compile all modules, run unit tests, and produce the necessary artifacts.

For development, you can use the Gradle wrapper to launch the editor directly. Execute `./gradlew editor:run` to compile the editor module and launch JavaBlocks Studio. This is the primary development workflow, allowing you to iterate on your game while the engine is being actively developed.

The build system supports generating distribution packages for different platforms. Use `./gradlew desktop:dist` to create a distribution for the desktop platform, or `./gradlew android:assembleRelease` to build a signed APK for distribution through app stores. Each platform module provides appropriate tasks for creating release builds.

## Getting Started

New projects can be created through JavaBlocks Studio or by using the project templates. When you first launch the editor, you will see options to create a new project from scratch or from one of the included templates. Templates provide starting points for common game types, including 2D platformer, 3D action game, and interactive simulation projects.

The editor interface is organized into several main areas. The scene hierarchy panel on the left shows the tree structure of your current scene, allowing you to select, reorganize, and manage nodes. The main viewport in the center displays your scene and provides interactive editing tools. The property inspector on the right shows details for the currently selected node and allows you to modify component properties. Additional panels can be opened for asset management, console output, and other tools.

Your first steps should involve adding nodes to the scene and attaching components to give them behavior. Start by creating a root node for your scene, then add child nodes to represent game objects. Attach components like TransformComponent, RenderComponent, and PhysicsComponent to bring your nodes to life. The built-in component documentation provides detailed information about each component's properties and methods.

## Architecture Deep Dive

### Nodes and Scenes

The Node class serves as the fundamental building block for game objects in JavaBlocks. Each node maintains a list of its children and a reference to its parent, forming a hierarchical tree structure. This hierarchy drives transform propagation, where child node positions are calculated relative to their parents, and lifecycle management, where destroying a parent node recursively destroys its children.

Nodes do not contain game logic directly. Instead, they serve as containers for Components, which encapsulate specific functionality. This separation allows you to compose game objects from reusable parts. A character node might include a render component for visuals, a physics component for collision, an audio component for sounds, and a controller component for behavior, each contributed by a separate component instance.

The Scene class manages a collection of nodes at the root level and provides services for the entire scene. Scenes can be loaded from files, saved to disk, and transitioned between during gameplay. The scene system supports instancing, allowing the same scene to be loaded multiple times with independent state. This is particularly useful for enemies, items, and other objects that appear multiple times in a game.

### Components

Components are the primary units of functionality in JavaBlocks. Each component type defines a specific piece of behavior or data, such as rendering, physics, audio, or gameplay logic. Components attach to nodes and can reference their host node through the node property, enabling them to interact with the scene graph.

Component lifecycle is managed through a set of protected methods that subclasses can override. The onAttach method is called when a component is added to a node, allowing initialization that depends on the node hierarchy. The onEnable and onDisable methods are called when a node is enabled or disabled, enabling components to respond to activation state changes. The update method is called each frame for components that need per-frame processing.

Components communicate through several mechanisms. The signal system allows components to emit events that other components can listen for, enabling loose coupling between different game systems. Direct references between components can be established through the scene graph or through explicit references. The service locator pattern provides access to global systems without introducing tight coupling.

### Entity Component System

For performance-critical systems, JavaBlocks provides ECS abstractions that complement the node-component architecture. ECS systems operate on arrays of component data rather than objects, enabling cache-friendly iteration and SIMD optimizations. This approach is particularly valuable for systems that process many similar entities, such as particle updates, physics simulation, and AI calculations.

The ECS layer maintains separate arrays for each component type, with each array entry containing only the component's data fields. Systems iterate through these arrays, applying transformations and business logic to the data. This architecture minimizes memory allocations and improves cache utilization, resulting in better performance for entity-heavy scenes.

Hybrid objects that bridge the node and ECS worlds allow you to combine the organizational benefits of nodes with the performance benefits of ECS. You can annotate components to participate in ECS processing while maintaining their node-based attachment. This gives you the flexibility to use the appropriate architecture for each part of your game.

### Signal System

The signal system implements a Godot-inspired event mechanism that enables decoupled communication between game objects. Signals are declared as fields in component classes and can be connected to methods in other components or arbitrary objects. When a signal is emitted, all connected methods are invoked with the signal's arguments.

This approach allows components to communicate without holding direct references to each other. A health component can emit a died signal without knowing which other components might be interested in that event. This decoupling makes it easier to modify and extend games, as new components can react to existing events without modifying the emitting components.

Signals support connection to lambda expressions, enabling quick prototyping and simple event handlers. They also support one-shot connections that automatically disconnect after being triggered once. The signal system includes connection groups and disconnection methods for more complex event management scenarios.

## API Reference

The JavaBlocks API is organized into packages that correspond to major engine systems. The core.scene package contains node, scene, and component base classes along with the scene graph implementation. The core.rendering package provides rendering components, materials, and shader support. The core.physics package includes collision shapes, rigid bodies, and joint implementations.

The core.audio package contains sound components and audio management classes. The core.input package provides input handling for keyboard, mouse, gamepad, and touch input. The core.animation package includes animation clips, skeletal animation, and blend tree implementations. The core.ai package offers navigation mesh support, pathfinding, and behavior tree components.

Platform-specific code resides in the desktop, android, and other platform packages. The editor package contains all editor UI code, including the main editor window, hierarchy view, property inspector, and viewport. The networking package includes replication, message passing, and server infrastructure. The plugins package provides the plugin API and plugin management system.

## Contributing

Contributions to JavaBlocks are welcome and appreciated. Before beginning work on a significant contribution, please open an issue to discuss your planned changes. This helps coordinate efforts and ensures that contributions align with the project's direction.

Code contributions should follow the existing code style and include appropriate tests. The project uses standard Java conventions with four-space indentation and braces on new lines for control structures. Pull requests should be focused on a single feature or bug fix to make review easier.

Documentation improvements, bug reports, and feature suggestions are valuable contributions even if they do not involve code changes. The issue tracker is the right place to report bugs and request features. For questions about using JavaBlocks, the community forum provides a space for discussion and help from other developers.

## License

JavaBlocks is licensed under the MIT License, a permissive license that allows commercial use, modification, distribution, and private use. This license applies to the engine code and tools. Third-party libraries included in the distribution have their own licenses, which are documented in the dependencies file.

This means you are free to use JavaBlocks for any purpose, including commercial games and applications. You can modify the engine source code to suit your needs. The only requirement is that you include the copyright notice and license permission notice in any copies or substantial portions of the software.

## Community

The JavaBlocks community provides resources for learning, sharing, and getting help. The official documentation includes tutorials, API documentation, and guides for common tasks. The community forum is a place to ask questions, share your projects, and connect with other JavaBlocks developers.

For announcements and development updates, follow the official blog and social media channels. Contributing developers and power users often share tips, techniques, and example projects through these channels. Engaging with the community is a great way to learn best practices and discover capabilities you might not have known existed.

## Acknowledgments

JavaBlocks stands on the shoulders of open source projects and the game development community. The LibGDX framework provides the foundation for rendering, physics, audio, and input handling. The jOML library handles linear algebra operations. Various other libraries contribute specific capabilities throughout the engine.

The Godot Engine's node architecture and signal system served as major inspirations for JavaBlocks' design. The data-oriented design patterns in JavaBlocks draw from discussions and implementations in the game development community about ECS architectures. Thanks to all developers who have contributed to these projects and shared their knowledge freely.
