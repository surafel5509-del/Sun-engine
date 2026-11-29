package com.k2dengine.physics

import com.badlogic.gdx.math.Vector2 as GdxVector2
import com.badlogic.gdx.physics.box2d.*
import com.k2dengine.core.Component
import com.k2dengine.core.GameObject
import com.k2dengine.math.Vector2
import com.k2dengine.scene.Scene
import com.k2dengine.scene.SceneManager

/**
 * Physics system managing Box2D world and simulation.
 */
class PhysicsManager {
    
    private var _world: World? = null
    private var _contactListener: ContactListener? = null
    private var _queryCallback: QueryCallback? = null
    private var _rayCastCallback: RayCastCallback? = null
    
    var gravity: Vector2 = Vector2(0f, -9.81f)
        set(value) {
            field = value
            _world?.gravity = value.toGdx()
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
    
    val world: World get() = _world!!
    
    fun initialize() {
        _world = World(gravity.toGdx(), true)
        _contactListener = object : ContactListener {
            override fun beginContact(contact: Contact) { onBeginContact(contact) }
            override fun endContact(contact: Contact) { onEndContact(contact) }
            override fun preSolve(contact: Contact, oldManifold: Manifold) { onPreSolve(contact, oldManifold) }
            override fun postSolve(contact: Contact, impulse: ContactImpulse) { onPostSolve(contact, impulse) }
        }
        _world!!.setContactListener(_contactListener!!)
    }
    
    fun step(deltaTime: Float) {
        if (!autoSimulation) return
        _world?.step(deltaTime, velocityIterations, positionIterations)
    }
    
    fun dispose() {
        _world?.dispose()
        _world = null
    }
    
    // Body creation
    fun createBody(bodyDef: BodyDef): Body = _world!!.createBody(bodyDef)
    
    fun createBody(position: Vector2 = Vector2.ZERO, angle: Float = 0f, type: BodyDef.BodyType = BodyDef.BodyType.DynamicBody): Body {
        val def = BodyDef().apply {
            this.type = type
            this.position.set(position.toGdx())
            this.angle = angle
        }
        return createBody(def)
    }
    
    // Fixture creation helpers
    fun createCircleFixture(body: Body, radius: Float, density: Float = 1f, friction: Float = 0.3f, restitution: Float = 0f): Fixture {
        val shape = CircleShape().apply { this.radius = radius }
        val fixtureDef = FixtureDef().apply {
            this.shape = shape
            this.density = density
            this.friction = friction
            this.restitution = restitution
        }
        return body.createFixture(fixtureDef).also { shape.dispose() }
    }
    
    fun createBoxFixture(body: Body, width: Float, height: Float, density: Float = 1f, friction: Float = 0.3f, restitution: Float = 0f): Fixture {
        val shape = PolygonShape().apply { setAsBox(width * 0.5f, height * 0.5f) }
        val fixtureDef = FixtureDef().apply {
            this.shape = shape
            this.density = density
            this.friction = friction
            this.restitution = restitution
        }
        return body.createFixture(fixtureDef).also { shape.dispose() }
    }
    
    fun createPolygonFixture(body: Body, vertices: List<Vector2>, density: Float = 1f, friction: Float = 0.3f, restitution: Float = 0f): Fixture {
        val shape = PolygonShape().apply {
            set(vertices.map { it.toGdx() }.toTypedArray())
        }
        val fixtureDef = FixtureDef().apply {
            this.shape = shape
            this.density = density
            this.friction = friction
            this.restitution = restitution
        }
        return body.createFixture(fixtureDef).also { shape.dispose() }
    }
    
    fun createEdgeFixture(body: Body, start: Vector2, end: Float, density: Float = 0f): Fixture {
        val shape = EdgeShape().apply { set(start.toGdx(), end.toGdx()) }
        val fixtureDef = FixtureDef().apply {
            this.shape = shape
            this.density = density
        }
        return body.createFixture(fixtureDef).also { shape.dispose() }
    }
    
    fun createChainFixture(body: Body, vertices: List<Vector2>, loop: Boolean = false, density: Float = 0f): Fixture {
        val shape = ChainShape()
        if (loop) {
            shape.createLoop(vertices.map { it.toGdx() }.toTypedArray())
        } else {
            shape.createChain(vertices.map { it.toGdx() }.toTypedArray())
        }
        val fixtureDef = FixtureDef().apply {
            this.shape = shape
            this.density = density
        }
        return body.createFixture(fixtureDef).also { shape.dispose() }
    }
    
    // Queries
    fun queryAABB(callback: (Fixture) -> Boolean, aabb: AABB): List<Fixture> {
        val results = mutableListOf<Fixture>()
        _queryCallback = QueryCallback { fixture ->
            if (callback(fixture)) results.add(fixture)
            true
        }
        _world?.QueryAABB(_queryCallback!!, aabb)
        return results
    }
    
    fun queryPoint(point: Vector2): List<Fixture> {
        val aabb = AABB().apply {
            lowerBound.set(point.x - 0.001f, point.y - 0.001f)
            upperBound.set(point.x + 0.001f, point.y + 0.001f)
        }
        return queryAABB({ true }, aabb)
    }
    
    fun rayCast(callback: (Fixture, Vector2, Vector2, Float) -> Float, start: Vector2, end: Vector2): List<RayCastHit> {
        val results = mutableListOf<RayCastHit>()
        _rayCastCallback = RayCastCallback { fixture, point, normal, fraction ->
            val hitFraction = callback(fixture, Vector2(point.x, point.y), Vector2(normal.x, normal.y), fraction)
            if (hitFraction >= 0f) {
                results.add(RayCastHit(fixture, Vector2(point.x, point.y), Vector2(normal.x, normal.y), fraction))
            }
            hitFraction
        }
        _world?.rayCast(_rayCastCallback!!, start.toGdx(), end.toGdx())
        return results.sortedBy { it.fraction }
    }
    
    fun rayCastFirst(start: Vector2, end: Vector2): RayCastHit? {
        var hit: RayCastHit? = null
        _rayCastCallback = RayCastCallback { fixture, point, normal, fraction ->
            hit = RayCastHit(fixture, Vector2(point.x, point.y), Vector2(normal.x, normal.y), fraction)
            fraction // Stop at first hit
        }
        _world?.rayCast(_rayCastCallback!!, start.toGdx(), end.toGdx())
        return hit
    }
    
    // Debug drawing
    fun drawDebug(renderManager: com.k2dengine.rendering.RenderManager) {
        // TODO: Implement Box2D debug draw
    }
    
    companion object {
        val PIXELS_PER_METER = 100f
        val METERS_PER_PIXEL = 1f / PIXELS_PER_METER
        
        fun pixelsToMeters(pixels: Float): Float = pixels * METERS_PER_PIXEL
        fun metersToPixels(meters: Float): Float = meters * PIXELS_PER_METER
        fun pixelsToMeters(vec: Vector2): Vector2 = vec * METERS_PER_PIXEL
        fun metersToPixels(vec: Vector2): Vector2 = vec * PIXELS_PER_METER
    }
}

/**
 * Ray cast hit result.
 */
data class RayCastHit(
    val fixture: Fixture,
    val point: Vector2,
    val normal: Vector2,
    val fraction: Float
) {
    val body: Body get() = fixture.body
    val gameObject: GameObject? get() = body.userData as? GameObject
    val collider: Collider? get() = fixture.userData as? Collider
}

/**
 * Base collider component.
 */
abstract class Collider : Component() {
    
    internal var _body: Body? = null
    internal var _fixtures = mutableListOf<Fixture>()
    internal var _dirty = true
    
    var density = 1f
    var friction = 0.3f
    var restitution = 0f
    var isTrigger = false
    var offset = Vector2.ZERO
    var categoryBits: Short = 0x0001
    var maskBits: Short = 0xFFFF
    var groupIndex: Short = 0
    
    val body: Body? get() = _body
    val fixtures: List<Fixture> get() = _fixtures.toList()
    
    override fun onAwake() {
        createBody()
        createFixtures()
    }
    
    override fun onStart() {
        syncTransformToBody()
    }
    
    override fun onUpdate(deltaTime: Float) {
        if (_dirty) {
            recreateFixtures()
            _dirty = false
        }
        syncBodyToTransform()
    }
    
    override fun onFixedUpdate(fixedDeltaTime: Float) {
        // Physics runs on fixed timestep
    }
    
    override fun onDisable() {
        _body?.isActive = false
    }
    
    override fun onEnable() {
        _body?.isActive = true
    }
    
    override fun onDestroy() {
        destroyBody()
    }
    
    protected abstract fun createFixtures()
    
    protected fun createBody() {
        val physics = PhysicsManager()
        val pos = transform.worldPosition
        val angle = transform.worldRotation
        _body = physics.createBody(pos, angle, getBodyType())
        _body!!.userData = gameObject
        _body!!.fixedRotation = shouldFixRotation()
    }
    
    protected fun destroyBody() {
        _body?.let { body ->
            PhysicsManager().world.destroyBody(body)
            _body = null
            _fixtures.clear()
        }
    }
    
    protected open fun getBodyType(): BodyDef.BodyType = BodyDef.BodyType.DynamicBody
    protected open fun shouldFixRotation(): Boolean = false
    
    fun markDirty() { _dirty = true }
    
    private fun recreateFixtures() {
        for (fixture in _fixtures) {
            _body?.destroyFixture(fixture)
        }
        _fixtures.clear()
        createFixtures()
    }
    
    private fun syncTransformToBody() {
        _body?.let { body ->
            body.transform.set(transform.worldPosition.toGdx(), transform.worldRotation)
        }
    }
    
    private fun syncBodyToTransform() {
        _body?.let { body ->
            if (body.type == BodyDef.BodyType.DynamicBody) {
                transform.position.set(body.position.x, body.position.y)
                transform.rotation = body.angle
            }
        }
    }
    
    // Filter
    fun setFilterData(categoryBits: Short, maskBits: Short, groupIndex: Short = 0) {
        this.categoryBits = categoryBits
        this.maskBits = maskBits
        this.groupIndex = groupIndex
        for (fixture in _fixtures) {
            val filter = fixture.filterData.apply {
                this.categoryBits = categoryBits
                this.maskBits = maskBits
                this.groupIndex = groupIndex
            }
            fixture.filterData = filter
        }
    }
    
    // Collision callbacks (override in subclass)
    fun onCollisionEnter(other: Collider, contact: Contact) {}
    fun onCollisionExit(other: Collider, contact: Contact) {}
    fun onCollisionStay(other: Collider, contact: Contact) {}
    fun onTriggerEnter(other: Collider, contact: Contact) {}
    fun onTriggerExit(other: Collider, contact: Contact) {}
    fun onTriggerStay(other: Collider, contact: Contact) {}
}

/**
 * Circle collider.
 */
class CircleCollider : Collider() {
    var radius = 0.5f
    
    override fun createFixtures() {
        _body?.let { body ->
            val fixture = PhysicsManager().createCircleFixture(body, radius, density, friction, restitution)
            fixture.isSensor = isTrigger
            fixture.userData = this
            _fixtures.add(fixture)
        }
    }
}

/**
 * Box collider.
 */
class BoxCollider : Collider() {
    var size = Vector2(1f, 1f)
    
    override fun createFixtures() {
        _body?.let { body ->
            val fixture = PhysicsManager().createBoxFixture(body, size.x, size.y, density, friction, restitution)
            fixture.isSensor = isTrigger
            fixture.userData = this
            _fixtures.add(fixture)
        }
    }
}

/**
 * Polygon collider.
 */
class PolygonCollider : Collider() {
    var vertices: List<Vector2> = listOf(
        Vector2(-0.5f, -0.5f),
        Vector2(0.5f, -0.5f),
        Vector2(0.5f, 0.5f),
        Vector2(-0.5f, 0.5f)
    )
    
    override fun createFixtures() {
        _body?.let { body ->
            val fixture = PhysicsManager().createPolygonFixture(body, vertices, density, friction, restitution)
            fixture.isSensor = isTrigger
            fixture.userData = this
            _fixtures.add(fixture)
        }
    }
}

/**
 * Edge collider.
 */
class EdgeCollider : Collider() {
    var start = Vector2(-0.5f, 0f)
    var end = Vector2(0.5f, 0f)
    
    override fun createFixtures() {
        _body?.let { body ->
            val fixture = PhysicsManager().createEdgeFixture(body, start, end, density)
            fixture.isSensor = isTrigger
            fixture.userData = this
            _fixtures.add(fixture)
        }
    }
    
    override fun getBodyType(): BodyDef.BodyType = BodyDef.BodyType.StaticBody
}

/**
 * RigidBody component for physics simulation.
 */
class RigidBody : Component() {
    
    var bodyType: BodyDef.BodyType = BodyDef.BodyType.DynamicBody
        set(value) {
            field = value
            _body?.type = value
        }
    
    var mass = 1f
    var linearDamping = 0f
    var angularDamping = 0f
    var fixedRotation = false
    var bullet = false
    var gravityScale = 1f
    var sleepAllowed = true
    var awake = true
    
    internal var _body: Body? = null
    
    val body: Body? get() = _body
    val velocity: Vector2 get() = _body?.linearVelocity?.let { Vector2(it.x, it.y) } ?: Vector2.ZERO
    val angularVelocity: Float get() = _body?.angularVelocity ?: 0f
    
    override fun onAwake() {
        val physics = PhysicsManager()
        _body = physics.createBody(transform.worldPosition, transform.worldRotation, bodyType)
        _body!!.userData = gameObject
        applyProperties()
    }
    
    override fun onStart() {
        syncTransformToBody()
    }
    
    override fun onUpdate(deltaTime: Float) {
        syncBodyToTransform()
    }
    
    override fun onDestroy() {
        _body?.let { PhysicsManager().world.destroyBody(it) }
        _body = null
    }
    
    private fun applyProperties() {
        _body?.let { body ->
            body.massData = com.badlogic.gdx.physics.box2d.MassData().apply {
                mass = mass
            }
            body.linearDamping = linearDamping
            body.angularDamping = angularDamping
            body.fixedRotation = fixedRotation
            body.bullet = bullet
            body.gravityScale = gravityScale
            body.sleepAllowed = sleepAllowed
            body.awake = awake
        }
    }
    
    private fun syncTransformToBody() {
        _body?.transform.set(transform.worldPosition.toGdx(), transform.worldRotation)
    }
    
    private fun syncBodyToTransform() {
        _body?.let { body ->
            if (body.type == BodyDef.BodyType.DynamicBody) {
                transform.position.set(body.position.x, body.position.y)
                transform.rotation = body.angle
            }
        }
    }
    
    // Force/torque
    fun addForce(force: Vector2, worldPoint: Vector2? = null, wake: Boolean = true) {
        _body?.applyForce(force.toGdx(), worldPoint?.toGdx() ?? _body!!.worldCenter, wake)
    }
    
    fun addForceAtPosition(force: Vector2, position: Vector2, wake: Boolean = true) {
        addForce(force, position, wake)
    }
    
    fun addTorque(torque: Float, wake: Boolean = true) {
        _body?.applyTorque(torque, wake)
    }
    
    fun addLinearImpulse(impulse: Vector2, worldPoint: Vector2? = null, wake: Boolean = true) {
        _body?.applyLinearImpulse(impulse.toGdx(), worldPoint?.toGdx() ?? _body!!.worldCenter, wake)
    }
    
    fun addAngularImpulse(impulse: Float, wake: Boolean = true) {
        _body?.applyAngularImpulse(impulse, wake)
    }
    
    fun setVelocity(velocity: Vector2) {
        _body?.linearVelocity = velocity.toGdx()
    }
    
    fun setAngularVelocity(velocity: Float) {
        _body?.angularVelocity = velocity
    }
    
    fun getVelocityAtPoint(worldPoint: Vector2): Vector2 {
        return _body?.getLinearVelocityFromWorldPoint(worldPoint.toGdx())?.let { Vector2(it.x, it.y) } ?: Vector2.ZERO
    }
    
    // Mass
    fun setMass(mass: Float) {
        this.mass = mass
        _body?.massData = com.badlogic.gdx.physics.box2d.MassData().apply { this.mass = mass }
    }
    
    fun getMass(): Float = _body?.mass ?? mass
    
    fun getInertia(): Float = _body?.inertia ?? 0f
    
    fun getMassCenter(): Vector2 = _body?.worldCenter?.let { Vector2(it.x, it.y) } ?: transform.worldPosition
    
    // Sleep
    fun sleep() { _body?.setAwake(false) }
    fun wake() { _body?.setAwake(true) }
    val isAwake: Boolean get() = _body?.isAwake == true
    val isSleeping: Boolean get() = _body?.isSleeping == true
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
        _joint?.let { PhysicsManager().world.destroyJoint(it) }
        _joint = null
    }
    
    protected abstract fun createJoint()
    
    val joint: com.badlogic.gdx.physics.box2d.Joint? get() = _joint
}

class DistanceJoint : Joint() {
    var anchorA = Vector2.ZERO
    var anchorB = Vector2.ZERO
    var length = 1f
    var frequency = 0f
    var dampingRatio = 0f
    
    override fun createJoint() {
        val bodyA = getComponent<RigidBody>()?.body
        val bodyB = connectedBody?.body
        require(bodyA != null && bodyB != null) { "Both bodies required" }
        
        val def = com.badlogic.gdx.physics.box2d.joints.DistanceJointDef().apply {
            initialize(bodyA, bodyB, anchorA.toGdx(), anchorB.toGdx())
            this.length = this@DistanceJoint.length
            this.frequencyHz = this@DistanceJoint.frequency
            this.dampingRatio = this@DistanceJoint.dampingRatio
            this.collideConnected = this@Joint.collideConnected
        }
        _joint = PhysicsManager().world.createJoint(def)
    }
}

class RevoluteJoint : Joint() {
    var anchor = Vector2.ZERO
    var motorEnabled = false
    var motorSpeed = 0f
    var maxMotorTorque = 0f
    var limitEnabled = false
    var lowerAngle = 0f
    var upperAngle = 0f
    
    override fun createJoint() {
        val bodyA = getComponent<RigidBody>()?.body
        val bodyB = connectedBody?.body
        require(bodyA != null && bodyB != null) { "Both bodies required" }
        
        val def = com.badlogic.gdx.physics.box2d.joints.RevoluteJointDef().apply {
            initialize(bodyA, bodyB, anchor.toGdx())
            this.enableMotor = this@RevoluteJoint.motorEnabled
            this.motorSpeed = this@RevoluteJoint.motorSpeed
            this.maxMotorTorque = this@RevoluteJoint.maxMotorTorque
            this.enableLimit = this@RevoluteJoint.limitEnabled
            this.lowerAngle = this@RevoluteJoint.lowerAngle
            this.upperAngle = this@RevoluteJoint.upperAngle
            this.collideConnected = this@Joint.collideConnected
        }
        _joint = PhysicsManager().world.createJoint(def)
    }
}

class PrismaticJoint : Joint() {
    var anchor = Vector2.ZERO
    var axis = Vector2(1f, 0f)
    var motorEnabled = false
    var motorSpeed = 0f
    var maxMotorForce = 0f
    var limitEnabled = false
    var lowerTranslation = 0f
    var upperTranslation = 0f
    
    override fun createJoint() {
        val bodyA = getComponent<RigidBody>()?.body
        val bodyB = connectedBody?.body
        require(bodyA != null && bodyB != null) { "Both bodies required" }
        
        val def = com.badlogic.gdx.physics.box2d.joints.PrismaticJointDef().apply {
            initialize(bodyA, bodyB, anchor.toGdx(), axis.toGdx())
            this.enableMotor = this@PrismaticJoint.motorEnabled
            this.motorSpeed = this@PrismaticJoint.motorSpeed
            this.maxMotorForce = this@PrismaticJoint.maxMotorForce
            this.enableLimit = this@PrismaticJoint.limitEnabled
            this.lowerTranslation = this@PrismaticJoint.lowerTranslation
            this.upperTranslation = this@PrismaticJoint.upperTranslation
            this.collideConnected = this@Joint.collideConnected
        }
        _joint = PhysicsManager().world.createJoint(def)
    }
}

/**
 * Physics utility functions.
 */
object PhysicsUtils {
    fun createBoxBody(position: Vector2, size: Vector2, bodyType: BodyDef.BodyType = BodyDef.BodyType.DynamicBody, density: Float = 1f): Body {
        val physics = PhysicsManager()
        val body = physics.createBody(position, 0f, bodyType)
        physics.createBoxFixture(body, size.x, size.y, density)
        return body
    }
    
    fun createCircleBody(position: Vector2, radius: Float, bodyType: BodyDef.BodyType = BodyDef.BodyType.DynamicBody, density: Float = 1f): Body {
        val physics = PhysicsManager()
        val body = physics.createBody(position, 0f, bodyType)
        physics.createCircleFixture(body, radius, density)
        return body
    }
}