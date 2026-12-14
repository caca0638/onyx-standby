package com.standby.amoled.classic.ui

import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.OverScroller
import kotlin.math.abs

/**
 * Lightweight horizontal snap pager (zero RecyclerView/ViewPager2 dependencies, compatible with API 19+).
 */
class ClassicPagerView(context: Context) : ViewGroup(context) {

    var currentPage: Int = 1
        private set

    var onPageSelected: ((Int) -> Unit)? = null

    private val scroller = OverScroller(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private var velocityTracker: VelocityTracker? = null

    private var lastTouchX = 0f
    private var startTouchX = 0f
    private var startTouchY = 0f
    private var isDragging = false

    fun setCurrentPage(index: Int, smooth: Boolean) {
        val count = childCount
        if (count == 0) {
            currentPage = index.coerceAtLeast(0)
            return
        }
        val target = index.coerceIn(0, count - 1)
        val changed = currentPage != target
        currentPage = target
        val targetX = target * width
        if (!smooth || width == 0) {
            scroller.abortAnimation()
            scrollTo(targetX, 0)
        } else {
            val dx = targetX - scrollX
            scroller.startScroll(scrollX, 0, dx, 0, 260)
            invalidate()
        }
        if (changed) {
            onPageSelected?.invoke(target)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val childWSpec = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val childHSpec = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(childWSpec, childHSpec)
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val pageW = r - l
        val pageH = b - t
        for (i in 0 until childCount) {
            getChildAt(i).layout(i * pageW, 0, (i + 1) * pageW, pageH)
        }
        if (changed && pageW > 0) {
            scrollTo(currentPage.coerceIn(0, (childCount - 1).coerceAtLeast(0)) * pageW, 0)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (childCount <= 1) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startTouchX = ev.x
                startTouchY = ev.y
                lastTouchX = ev.x
                isDragging = !scroller.isFinished
                if (isDragging) scroller.abortAnimation()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - startTouchX)
                val dy = abs(ev.y - startTouchY)
                if (dx > touchSlop && dx > dy * 1.15f) {
                    isDragging = true
                    lastTouchX = ev.x
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }
        return isDragging
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (childCount <= 1 || width == 0) return super.onTouchEvent(event)
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                startTouchX = event.x
                lastTouchX = event.x
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (lastTouchX - event.x).toInt()
                lastTouchX = event.x
                val maxScroll = (childCount - 1) * width
                val nextX = (scrollX + dx).coerceIn(0, maxScroll)
                scrollTo(nextX, 0)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tracker = velocityTracker
                tracker?.computeCurrentVelocity(1000)
                val vx = tracker?.xVelocity ?: 0f
                val nextPage = when {
                    vx < -minFlingVelocity * 3f -> (currentPage + 1).coerceAtMost(childCount - 1)
                    vx > minFlingVelocity * 3f -> (currentPage - 1).coerceAtLeast(0)
                    else -> ((scrollX + width / 2) / width).coerceIn(0, childCount - 1)
                }
                setCurrentPage(nextPage, smooth = true)
                velocityTracker?.recycle()
                velocityTracker = null
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.currX, scroller.currY)
            postInvalidateOnAnimation()
        }
    }
}
