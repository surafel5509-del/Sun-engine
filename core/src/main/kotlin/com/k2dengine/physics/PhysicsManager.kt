package com.k2dengine.physics

import com.badlogic.gdx.math.Vector2 as GdxVector2
import com.badlogic.gdx.physics.box2d.Body
import com.badlogic.gdx.physics.box2d.BodyDef
import com.badlogic.gdx.physics.box2d.ChainShape
import com.badlogic.gdx.physics.box2d.CircleShape
import com.badlogic.gdx.physics.box2d.Contact
import com.badlogic.gdx.physics.box2d.ContactImpulse
import com.badlogic.gdx.physics.box2d.ContactListener
import com.badlogic.gdx.physics.box2d.EdgeShape
import com.badlogic.gdx.physics.box2d.Fixture
import com.badlogic.gdx.physics.box2d.FixtureDef
import com.badlogic.gdx.physics.box2d.Manifold
import com.badlogic.gdx.physics.box2d.PolygonShape
import com.badlogic.gdx.physics.box2d.QueryCallback
import com.badlogic.gdx.physics.box2d.World
import com.badlogic.gdx.physics.box2d.joints.DistanceJointDef
import com.badlogic.gdx.physics.box2d.joints.PrismaticJointDef
import com.badlogic.gdx.physics.box2d.joints.RevoluteJointDef
import com.k2dengine.core.Component
import com.k2dengine.core.GameObject
import com.k2dengine.math.Vector2
import java.util.IdentityHashMap

/** Converts engine pixel units into Box2D metres. */
internal fun Vector2.toMeters(): Vector2 =
    Vector2(x * PhysicsManager.METERS_PER_PIXEL, y * PhysicsManager.METERS_PER_PIXEL)

/** Converts Box2D metres into engine pixel units. */
internal fun Vector2.toPixels(): Vector2 =
    Vector2(x * PhysicsManager.PIXELS_PER_METER, y * PhysicsManager.PIXELS_PER_METER)


/**
 * Physics system managing the Box2D world and simulation.
 *
 * The engine works in "pixel" units, therefore the default gravity is
 * expressed in pixels/second squared.
 */
class PhysicsManager {

    companion object {
        /** The most recently initialised manager - used by components. */
        @Volatile
        var current: PhysicsManager? = null
            private set

        /** Pixels per world unit, used when converting to Box2D meters. */
        const val PIXELS_PER_METER: Float = 32f
        const val METERS_PER_PIXEL: Float = 1f / PIXELS_PER_METER
    }

    private var _world: World? = null
    private val _bodies = IdentityHashMap<GameObject, Body>()

    var gravity: Vector2 = Vector2(0f, -980f)
        set(value) {
            field = value
            _world?.gravity = Vector2(value.x * METERS_PER_PIXEL, value.y * METERS_PER_PIXEL).toGdx()
        }

    var velocityIterations = 8
    var positionIterations = 3
    var autoSimulation = true
    var fixedTimeStep = 1f / 60f

    // Collision callbacks
    var onBeginContact: (Contact) -> Unit = {}
    var onEndContact: (Contact) -> Unit = {}
    var onPreSolve: (Contact, Manifold) -> Unit = { _, _ -> }
    var onPostSolve: (Contact, ContactImpulse) -> Unit = { _, _ -> }

    val world: World
        get() {
            if (_world == null) initialize()
            return _world!!
        }

    fun initialize() {
        if (_world != null) return
        _world = World(
            Vector2(gravity.x * METERS_PER_PIXEL, gravity.y * METERS_PER_PIXEL).toGdx(),
            true
        ).also { world ->
            world.setContactListener(object : ContactListener {
                override fun beginContact(contact: Contact) {
                    onBeginContact(contact)
                    dispatchCollisionCallbacks(contact, true)
                }

                override fun endContact(contact: Contact) {
                    onEndContact(contact)
                    dispatchCollisionCallbacks(contact, false)
                }

                override fun preSolve(contact: Contact, oldManifold: Manifold) =
                    onPreSolve(contact, oldManifold)

                override fun postSolve(contact: Contact, impulse: ContactImpulse) =
                    onPostSolve(contact, impulse)
            })
        }
        current = this
    }

    fun step(deltaTime: Float = fixedTimeStep) {
        if (!autoSimulation) return
        val world = _world ?: return
        world.step(deltaTime.coerceIn(0f, 1f / 15f), velocityIterations, positionIterations)
    }

    fun dispose() {
        _bodies.clear()
        _world?.dispose()
        _world = null
        if (current === this) current = null
    }

    // ------------------------------------------------------------------
    // Body creation
    // ------------------------------------------------------------------

    /** Returns (creating if needed) the Box2D body bound to [gameObject]. */
    fun bodyFor(gameObject: GameObject, type: BodyDef.BodyType): Body {
        _bodies[gameObject]?.let { existing -> return existing }
        val def = BodyDef().apply {
            this.type = type
            position.set(
                gameObject.transform.worldPosition.x * METERS_PER_PIXEL,
                gameObject.transform.worldPosition.y * METERS_PER_PIXEL
            )
            angle = gameObject.transform.worldRotation
            fixedRotation = false
        }
        val body = world.createBody(def)
        body.userData = gameObject
        _bodies[gameObject] = body
        return body
    }

    fun bodyOf(gameObject: GameObject): Body? = _bodies[gameObject]

    fun destroyBody(gameObject: GameObject) {
        _bodies.remove(gameObject)?.let { world.destroyBody(it) }
    }

    fun createBody(position: Vector2, angle: Float = 0f, type: BodyDef.BodyType = BodyDef.BodyType.StaticBody): Body =
        world.createBody(BodyDef().apply {
            this.type = type
            this.position.set(position.x, position.y)
            this.angle = angle
        })

    /**
     * Creates a box fixture.
     *
     * The engine treats `transform.position` as the bottom-left corner of an
     * object, while a Box2D body's position is the origin of its shapes, so the
     * box is offset by half of its size. That way physics and rendering agree on
     * where an object is.
     */
    fun createBoxFixture(
        body: Body,
        width: Float,
        height: Float,
        density: Float = 1f,
        friction: Float = 0.3f,
        restitution: Float = 0f
    ): Fixture {
        val halfW = width * 0.5f * METERS_PER_PIXEL
        val halfH = height * 0.5f * METERS_PER_PIXEL
        val shape = PolygonShape().apply {
            setAsBox(halfW, halfH, GdxVector2(halfW, halfH), 0f)
        }
        return createFixture(body, shape, density, friction, restitution)
    }

    fun createCircleFixture(
        body: Body,
        radius: Float,
        density: Float = 1f,
        friction: Float = 0.3f,
        restitution: Float = 0f
    ): Fixture {
        val r = radius * METERS_PER_PIXEL
        val shape = CircleShape().apply {
            this.radius = r
            // keep the engine's bottom-left origin convention
            this.position = GdxVector2(r, r)
        }
        return createFixture(body, shape, density, friction, restitution)
    }

    fun createPolygonFixture(
        body: Body,
        vertices: List<Vector2>,
        density: Float = 1f,
        friction: Float = 0.3f,
        restitution: Float = 0f
    ): Fixture {
        val shape = PolygonShape().apply {
            set(vertices.map { GdxVector2(it.x * METERS_PER_PIXEL, it.y * METERS_PER_PIXEL) }.toTypedArray())
        }
        return createFixture(body, shape, density, friction, restitution)
    }

    fun createEdgeFixture(
        body: Body,
        start: Vector2,
        end: Vector2,
        density: Float = 0f,
        friction: Float = 0.3f
    ): Fixture {
        val shape = EdgeShape().apply {
            set(
                GdxVector2(start.x * METERS_PER_PIXEL, start.y * METERS_PER_PIXEL),
                GdxVector2(end.x * METERS_PER_PIXEL, end.y * METERS_PER_PIXEL)
            )
        }
        return createFixture(body, shape, density, friction, 0f)
    }

    fun createChainFixture(
        body: Body,
        vertices: List<Vector2>,
        loop: Boolean = false,
        density: Float = 0f
    ): Fixture {
        val points = vertices.map { GdxVector2(it.x * METERS_PER_PIXEL, it.y * METERS_PER_PIXEL) }
            .toTypedArray()
        val shape = ChainShape().apply {
            if (loop) createLoop(points) else createChain(points)
        }
        return createFixture(body, shape, density, 0.3f, 0f)
    }

    private fun createFixture(
        body: Body,
        shape: com.badlogic.gdx.physics.box2d.Shape,
        density: Float,
        friction: Float,
        restitution: Float
    ): Fixture {
        val fixtureDef = FixtureDef().apply {
            this.shape = shape
            this.density = density
            this.friction = friction
            this.restitution = restitution
        }
        return body.createFixture(fixtureDef).also { shape.dispose() }
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    fun queryAABB(
        callback: (Fixture) -> Boolean,
        aabb: com.badlogic.gdx.math.Rectangle
    ): List<Fixture> {
        val results = mutableListOf<Fixture>()
        val queryCallback = QueryCallback { fixture ->
            if (callback(fixture)) results.add(fixture)
            true
        }
        _world?.QueryAABB(queryCallback, aabb.x, aabb.y, aabb.x + aabb.width, aabb.y + aabb.height)
        return results
    }

    fun queryPoint(point: Vector2): List<Fixture> =
        queryAABB({ true }, com.badlogic.gdx.math.Rectangle(point.x - 0.5f, point.y - 0.5f, 1f, 1f))

    private fun dispatchCollisionCallbacks(contact: Contact, entering: Boolean) {
        val a = contact.fixtureA.userData as? Collider
        val b = contact.fixtureB.userData as? Collider
        if (a != null && b != null) {
            a.onCollision(b, entering)
            b.onCollision(a, entering)
        }
    }
}

/**
 * Base class for all 2D colliders.
 */
abstract class Collider : Component() {

    internal var _body: Body? = null
    internal val _fixtures = mutableListOf<Fixture>()

    var density = 1f
    var friction = 0.3f
    var restitution = 0f
    var isTrigger = false
    var offset = Vector2()
    var categoryBits: Short = 0x0001
    var maskBits: Short = 0xFFFF.toShort()
    var groupIndex: Short = 0

    val body: Body? get() = _body
    val fixtures: List<Fixture> get() = _fixtures.toList()

    protected open fun getBodyType(): BodyDef.BodyType = BodyDef.BodyType.StaticBody

    /** Creates the fixtures for this collider. */
    protected abstract fun createFixtures(physics: PhysicsManager, body: Body)

    internal fun onCollision(other: Collider, entering: Boolean) {
        val behaviour = gameObject.componentList.filterIsInstance<com.k2dengine.scripting.Behaviour>()
        for (b in behaviour) {
            if (entering) b.onCollisionEnter(other) else b.onCollisionExit(other)
        }
    }

    /** Rebuilds all fixtures, e.g. after changing [density]. */
    fun rebuild() {
        val physics = PhysicsManager.current ?: return
        val body = _body ?: return
        for (fixture in _fixtures) {
            body.destroyFixture(fixture)
        }
        _fixtures.clear()
        createFixtures(physics, body)
    }

    internal fun attach(physics: PhysicsManager) {
        // Reuse the body created by RigidBody (which owns the body type); only
        // create one with the collider default when no rigid body exists.
        val body = physics.bodyOf(gameObject) ?: physics.bodyFor(gameObject, getBodyType())
        _body = body
        _fixtures.clear()
        createFixtures(physics, body)
    }

    internal fun detach() {
        for (fixture in _fixtures.toList()) {
            _body?.destroyFixture(fixture)
        }
        _fixtures.clear()
        _body = null
    }
}

/**
 * Rectangular collider.
 */
class BoxCollider : Collider() {
    var size: Vector2 = Vector2(1f, 1f)

    override fun createFixtures(physics: PhysicsManager, body: Body) {
        val fixture = physics.createBoxFixture(body, size.x, size.y, density, friction, restitution)
        fixture.isSensor = isTrigger
        fixture.userData = this
        _fixtures.add(fixture)
    }

    override fun getBodyType(): BodyDef.BodyType =
        if (body?.type == BodyDef.BodyType.DynamicBody) BodyDef.BodyType.DynamicBody
        else BodyDef.BodyType.StaticBody
}

/**
 * Circular collider.
 */
class CircleCollider : Collider() {
    var radius = 0.5f

    override fun createFixtures(physics: PhysicsManager, body: Body) {
        val fixture = physics.createCircleFixture(body, radius, density, friction, restitution)
        fixture.isSensor = isTrigger
        fixture.userData = this
        _fixtures.add(fixture)
    }
}

/**
 * Convex polygon collider.
 */
class PolygonCollider : Collider() {
    var vertices: List<Vector2> = listOf(
        Vector2(-0.5f, -0.5f),
        Vector2(0.5f, -0.5f),
        Vector2(0.5f, 0.5f),
        Vector2(-0.5f, 0.5f)
    )

    override fun createFixtures(physics: PhysicsManager, body: Body) {
        val fixture = physics.createPolygonFixture(body, vertices, density, friction, restitution)
        fixture.isSensor = isTrigger
        fixture.userData = this
        _fixtures.add(fixture)
    }
}

/**
 * Edge (line) collider.
 */
class EdgeCollider : Collider() {
    var start: Vector2 = Vector2(-0.5f, 0f)
    var end: Vector2 = Vector2(0.5f, 0f)

    override fun createFixtures(physics: PhysicsManager, body: Body) {
        val fixture = physics.createEdgeFixture(body, start, end, density, friction)
        if (fixture.shape != null) fixture.isSensor = isTrigger
        fixture.userData = this
        _fixtures.add(fixture)
    }
}

/**
 * Rigid body component - drives the physics of a GameObject.
 */
class RigidBody : Component() {

    /**
     * Body type. Components are usually configured after `addComponent`, i.e.
     * after the body already exists, so the setters below push changes to the
     * live Box2D body instead of only storing them.
     */
    var bodyType: BodyDef.BodyType = BodyDef.BodyType.DynamicBody
        set(value) {
            field = value
            _body?.let { body ->
                if (body.type != value) {
                    body.type = value
                    body.resetMassData()
                    rebuildFixtures()
                }
            }
        }
    var mass: Float = 1f
        set(value) { field = value }
    var linearDamping: Float = 0f
        set(value) { field = value; _body?.linearDamping = value }
    var angularDamping: Float = 0f
        set(value) { field = value; _body?.angularDamping = value }
    var gravityScale: Float = 1f
        set(value) { field = value; _body?.gravityScale = value }
    var fixedRotation: Boolean = false
        set(value) { field = value; _body?.isFixedRotation = value }
    var bullet: Boolean = false
        set(value) { field = value; _body?.isBullet = value }
    var sleepAllowed: Boolean = true
        set(value) { field = value; _body?.isSleepingAllowed = value }
    var awake: Boolean = true
        set(value) { field = value; _body?.setAwake(value) }

    private fun rebuildFixtures() {
        for (collider in gameObject.componentList.filterIsInstance<Collider>()) {
            collider.rebuild()
        }
    }

    internal var _body: Body? = null

    val body: Body? get() = _body

    override fun onAwake() {
        attachBody()
    }

    override fun onDestroy() {
        val physics = PhysicsManager.current
        val body = _body
        _body = null
        if (physics != null) {
            physics.destroyBody(gameObject)
        } else if (body != null) {
            runCatching { body.world.destroyBody(body) }
        }
    }

    private fun attachBody() {
        val physics = PhysicsManager.current ?: PhysicsManager().also { it.initialize() }
        val body = physics.bodyFor(gameObject, bodyType)
        _body = body
        body.type = bodyType
        body.isFixedRotation = fixedRotation
        body.isBullet = bullet
        body.linearDamping = linearDamping
        body.angularDamping = angularDamping
        body.gravityScale = gravityScale
        body.setAwake(awake)
        body.isSleepingAllowed = sleepAllowed
        // Colliders already attached to the game object need their fixtures built.
        for (collider in gameObject.componentList.filterIsInstance<Collider>()) {
            if (collider.fixtures.isEmpty()) collider.attach(physics)
        }
    }

    /** Recreates the body with the current [bodyType] (static <-> dynamic). */
    fun rebuild() {
        _body?.let { body ->
            runCatching { body.world.destroyBody(body) }
        }
        _body = null
        attachBody()
    }

    override fun onUpdate(deltaTime: Float) {
        val body = _body ?: return
        if (body.type == BodyDef.BodyType.DynamicBody) return // the simulation owns it
        val p = transform.worldPosition
        body.setTransform(
            p.x * PhysicsManager.METERS_PER_PIXEL,
            p.y * PhysicsManager.METERS_PER_PIXEL,
            transform.worldRotation
        )
    }

    override fun onLateUpdate(deltaTime: Float) {
        syncFromBody()
    }

    fun syncFromBody() {
        val body = _body ?: return
        if (body.type == BodyDef.BodyType.DynamicBody) {
            // Box2D works in metres, the engine in pixels
            transform.setPosition(
                body.position.x * PhysicsManager.PIXELS_PER_METER,
                body.position.y * PhysicsManager.PIXELS_PER_METER
            )
            transform.setRotation(body.angle)
        }
    }

    var velocity: Vector2
        get() = _body?.linearVelocity
            ?.let { Vector2(it.x * PhysicsManager.PIXELS_PER_METER, it.y * PhysicsManager.PIXELS_PER_METER) }
            ?: Vector2()
        set(value) {
            _body?.linearVelocity = value.toMeters().toGdx()
        }

    var angularVelocity: Float
        get() = _body?.angularVelocity ?: 0f
        set(value) {
            _body?.angularVelocity = value
        }

    fun addForce(force: Vector2, worldPoint: Vector2? = null, wake: Boolean = true) {
        val body = _body ?: return
        body.applyForce(
            force.toMeters().toGdx(),
            worldPoint?.toMeters()?.toGdx() ?: body.worldCenter,
            wake
        )
    }

    fun addForceAtPosition(force: Vector2, position: Vector2, wake: Boolean = true) =
        addForce(force, position, wake)

    fun addTorque(torque: Float, wake: Boolean = true) {
        _body?.applyTorque(torque, wake)
    }

    fun addLinearImpulse(impulse: Vector2, worldPoint: Vector2? = null, wake: Boolean = true) {
        val body = _body ?: return
        body.applyLinearImpulse(
            impulse.toMeters().toGdx(),
            worldPoint?.toMeters()?.toGdx() ?: body.worldCenter,
            wake
        )
    }

    fun addAngularImpulse(impulse: Float, wake: Boolean = true) {
        _body?.applyAngularImpulse(impulse, wake)
    }

    fun getVelocityAtPoint(worldPoint: Vector2): Vector2 =
        _body?.getLinearVelocityFromWorldPoint(worldPoint.toMeters().toGdx())
            ?.let { Vector2(it.x * PhysicsManager.PIXELS_PER_METER, it.y * PhysicsManager.PIXELS_PER_METER) }
            ?: Vector2()

    fun sleep() { _body?.setAwake(false) }

    fun wake() { _body?.setAwake(true) }

    val isAwake: Boolean get() = _body?.isAwake == true

    val isSleeping: Boolean get() = _body?.isAwake == false

    val massValue: Float get() = _body?.mass ?: mass

    val inertia: Float get() = _body?.inertia ?: 0f

    val massCenter: Vector2 get() =
        _body?.worldCenter?.let {
            Vector2(it.x * PhysicsManager.PIXELS_PER_METER, it.y * PhysicsManager.PIXELS_PER_METER)
        } ?: transform.worldPosition
}

/**
 * Joint components.
 */
abstract class Joint : Component() {

    internal var _joint: com.badlogic.gdx.physics.box2d.Joint? = null
    var connectedBody: RigidBody? = null
    var collideConnected = false

    override fun onAwake() {
        createJoint()
    }

    override fun onDestroy() {
        val joint = _joint
        _joint = null
        if (joint != null) {
            val body = joint.bodyA
            runCatching { body.world.destroyJoint(joint) }
        }
    }

    protected abstract fun createJoint()

    val joint: com.badlogic.gdx.physics.box2d.Joint? get() = _joint

    protected fun bodies(): Pair<Body, Body>? {
        val bodyA = gameObject.getComponent<RigidBody>()?.body ?: return null
        val bodyB = connectedBody?.body ?: return null
        return bodyA to bodyB
    }
}

/**
 * Distance joint.
 */
class DistanceJoint : Joint() {
    var anchorA: Vector2 = Vector2()
    var anchorB: Vector2 = Vector2()
    var length: Float = 1f
    var frequency: Float = 0f
    var dampingRatio: Float = 0f

    override fun createJoint() {
        val (bodyA, bodyB) = bodies() ?: return
        val def = DistanceJointDef()
        def.initialize(
            bodyA,
            bodyB,
            anchorA.toGdx().add(bodyA.worldCenter),
            anchorB.toGdx().add(bodyB.worldCenter)
        )
        def.length = length
        def.frequencyHz = frequency
        def.dampingRatio = dampingRatio
        def.collideConnected = collideConnected
        _joint = bodyA.world.createJoint(def)
    }
}

/**
 * Revolute (hinge) joint.
 */
class RevoluteJoint : Joint() {
    var anchor: Vector2 = Vector2()
    var motorEnabled = false
    var motorSpeed = 0f
    var maxMotorTorque = 0f
    var limitEnabled = false
    var lowerAngle = 0f
    var upperAngle = 0f

    override fun createJoint() {
        val (bodyA, bodyB) = bodies() ?: return
        val def = RevoluteJointDef()
        def.initialize(bodyA, bodyB, anchor.toGdx())
        def.enableMotor = motorEnabled
        def.motorSpeed = motorSpeed
        def.maxMotorTorque = maxMotorTorque
        def.enableLimit = limitEnabled
        def.lowerAngle = lowerAngle
        def.upperAngle = upperAngle
        def.collideConnected = collideConnected
        _joint = bodyA.world.createJoint(def)
    }
}

/**
 * Prismatic (slider) joint.
 */
class PrismaticJoint : Joint() {
    var anchor: Vector2 = Vector2()
    var axis: Vector2 = Vector2(1f, 0f)
    var motorEnabled = false
    var motorSpeed = 0f
    var maxMotorForce = 0f
    var limitEnabled = false
    var lowerTranslation = 0f
    var upperTranslation = 0f

    override fun createJoint() {
        val (bodyA, bodyB) = bodies() ?: return
        val def = PrismaticJointDef()
        def.initialize(bodyA, bodyB, anchor.toGdx(), axis.toGdx())
        def.enableMotor = motorEnabled
        def.motorSpeed = motorSpeed
        def.maxMotorForce = maxMotorForce
        def.enableLimit = limitEnabled
        def.lowerTranslation = lowerTranslation
        def.upperTranslation = upperTranslation
        def.collideConnected = collideConnected
        _joint = bodyA.world.createJoint(def)
    }
}

/**
 * Physics utility functions.
 */
object PhysicsUtils {

    fun createBoxBody(
        physics: PhysicsManager,
        position: Vector2,
        size: Vector2,
        bodyType: BodyDef.BodyType = BodyDef.BodyType.DynamicBody,
        density: Float = 1f
    ): Body {
        val body = physics.createBody(position, 0f, bodyType)
        physics.createBoxFixture(body, size.x, size.y, density)
        return body
    }

    fun createCircleBody(
        physics: PhysicsManager,
        position: Vector2,
        radius: Float,
        bodyType: BodyDef.BodyType = BodyDef.BodyType.DynamicBody,
        density: Float = 1f
    ): Body {
        val body = physics.createBody(position, 0f, bodyType)
        physics.createCircleFixture(body, radius, density)
        return body
    }
}
