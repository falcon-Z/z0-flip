package dev.z0.flip;

import android.animation.*;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class TokenView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] coins = new Bitmap[2];
    private final RectF bounds = new RectF();
    private final Path outline = new Path();
    private final Matrix projection = new Matrix();
    private final float[] matrix = {1,0,0,0,1,0,0,0,1};
    private final float[][] axes = new float[3][3];
    private final Shader shadow = new RadialGradient(0,0,1,
            new int[]{0xcc000000,0x88000000,0}, new float[]{0,.60f,1}, Shader.TileMode.CLAMP);
    private final Shader brass = new LinearGradient(-1,0,1,0,
            new int[]{0xff77400d,0xffffce68,0xff995313,0xffe4a03b,0xff693408},null,Shader.TileMode.CLAMP);
    private float drift, power, firstHit = .69f;
    private int startFace, previousDie, previousOther;
    private int face, second;
    private boolean held;
    private int previousImpact;
    private Runnable impact;
    private ValueAnimator motion;
    private float phase = 1;
    private int turns = 4;

    TokenView(Context context) {
        super(context);
        coins[0] = BitmapFactory.decodeResource(getResources(), R.drawable.heads);
        coins[1] = BitmapFactory.decodeResource(getResources(), R.drawable.tails);
    }

    void show(int result, int other) {
        face = result;
        second = other;
        held = false;
        invalidate();
    }

    void rattle(boolean pair, int direction) {
        held = true;
        face = 2;
        second = pair ? 2 : 0;
        if (ValueAnimator.areAnimatorsEnabled()) {
            animate().cancel();
            setTranslationX(direction * getWidth() * .075f);
            setRotation(direction * 13);
            animate().translationX(0).rotation(0).setDuration(185)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2)).start();
        }
        invalidate();
    }

    void pulse() {
        if (!ValueAnimator.areAnimatorsEnabled() || phase < 1) return;
        setScaleX(.955f);
        setScaleY(.955f);
        animate().scaleX(1).scaleY(1).setDuration(175)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.5f)).start();
    }

    void toss(int result, int other, float direction, float strength, Runnable hit, Runnable finish) {
        animate().cancel();
        setScaleX(1); setScaleY(1);
        setTranslationX(0);
        setRotation(0);
        if (motion != null) motion.cancel();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            show(result, other);
            finish.run();
            return;
        }
        impact = hit;
        previousImpact = 0;
        drift = direction;
        power = strength;
        previousDie = face >= 2 ? face - 1 : 1;
        previousOther = second >= 2 ? second - 1 : 1;
        startFace = face < 2 ? face : 0;
        turns = (power > .72f ? 6 : 4) + (startFace == result ? 0 : 1);
        firstHit = result < 2 ? .69f : .49f;
        show(result, other);
        motion = ValueAnimator.ofFloat(0, 1);
        motion.setDuration((result < 2 ? 780 : 860) + (long)(power * 220));
        motion.setInterpolator(new LinearInterpolator());
        motion.addUpdateListener(anim -> {
            phase = (float) anim.getAnimatedValue();
            int bounce = phase < firstHit ? 0 : phase < .82f ? 1 : 2;
            if (bounce > previousImpact && phase < .95f) impact.run();
            previousImpact = bounce;
            invalidate();
        });
        motion.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                show(result, other);
                finish.run();
            }
        });
        motion.start();
    }

    private static float arc(float t) { return 4*t*(1-t); }

    @Override protected void onDraw(Canvas c) {
        float r = Math.min(getWidth()*.335f, getHeight()*.33f);
        if (r <= 0) return;
        c.translate(getWidth()/2f, getHeight()*.55f);
        if (second == 0) drawPiece(c, face, r, 1);
        else {
            float separation = r*(.61f + .13f*arc(phase));
            c.save();
            c.translate(-separation,-.22f*r);
            drawPiece(c, face, r*.49f, 1);
            c.restore();
            c.translate(separation,.22f*r);
            drawPiece(c, second, r*.49f, -1);
        }
    }

    private void drawPiece(Canvas c, int value, float r, int hand) {
        boolean coin = value < 2;
        float t = phase;
        float lift = t >= 1 ? 0 : t < firstHit ? arc(t/firstHit)
                : t < .82f ? (coin ? .045f : .30f)*arc((t-firstHit)/(.82f-firstHit))
                : (coin ? .012f : .08f)*arc((t-.82f)/.18f);
        lift *= .64f + .36f*power;
        float slide = arc(t)*drift*(second == 0 ? .23f : .12f);
        c.translate(r*slide,0);
        c.save();
        c.translate(.05f*r, r*(.11f+.12f*lift));
        float spread = r*((coin ? 1.25f : 1.19f)+.18f*lift);
        c.scale(spread, spread*.94f);
        paint.setShader(shadow);
        paint.setAlpha((int)(255-165*lift));
        c.drawCircle(0,0,1,paint);
        paint.setShader(null);
        paint.setAlpha(255);
        c.restore();
        c.translate(0,-r*(coin ? .48f : .24f)*lift);
        float zoom = r*(1+.10f*lift);
        c.scale(zoom,zoom);
        if (coin) {
            float settle = Math.max(0,(t-firstHit)/(1-firstHit));
            double angle = Math.PI*turns*Math.min(1,t/firstHit)
                    + .37*Math.sin(3*Math.PI*settle)*(1-settle);
            int side = (startFace + (int)Math.round(angle/Math.PI)) & 1;
            if (t >= 1) side = value;
            float height = Math.abs((float)Math.cos(angle));
            float depth = .055f + .092f*Math.abs((float)Math.sin(angle));
            c.rotate((drift*20-9)*arc(t));
            paint.setShader(brass);
            bounds.set(-1,-height,1,height);
            c.drawOval(bounds,paint);
            c.drawRect(-1,0,1,depth,paint);
            bounds.offset(0,depth);
            c.drawOval(bounds,paint);
            paint.setShader(null);
            paint.setColor(0x66723908);
            paint.setStrokeWidth(.008f);
            for(int i=-48;i<=48;i++) {
                float x=i/49f, y=height*(float)Math.sqrt(1-x*x);
                c.drawLine(x,y,x,y+depth,paint);
            }
            bounds.set(-1,-height,1,height);
            paint.setColor(Color.WHITE);
            c.drawBitmap(coins[side],null,bounds,paint);
        } else {
            float remaining = (1-t)*(1-t);
            c.rotate(hand*(-9 + 360*remaining));
            c.scale(.66f,.66f);
            int from = hand == 1 ? previousDie : previousOther;
            int to = value-1;
            double x = pitch(to) + remaining*(pitch(from)-pitch(to)+4*Math.PI*hand);
            double y = yaw(to) + remaining*(yaw(from)-yaw(to)+2*Math.PI);
            cube(c,to,x,y,hand);
        }
    }

    // The positive X, Y and Z faces carry 2, 3 and 1 respectively.
    private static double pitch(int face) {
        return face == 3 ? Math.PI/2 : face == 4 ? -Math.PI/2 : face == 6 ? Math.PI : 0;
    }

    private static double yaw(int face) {
        return face == 2 ? -Math.PI/2 : face == 5 ? Math.PI/2 : 0;
    }

    // Columns of the cube rotation. Only faces with a positive camera-facing normal are visible.
    private void cube(Canvas c, int number, double x, double y, int hand) {
        float a=(float)Math.cos(x), b=(float)Math.sin(x);
        float d=(float)Math.cos(y), e=(float)Math.sin(y);
        axis(0,d,0,-e);
        axis(1,b*e,a,b*d);
        axis(2,a*e,-b,a*d);
        // A fixed viewing angle leaves two side faces visible at rest.
        float cos = (float)Math.cos(.20), sin = (float)Math.sin(.20);
        for (float[] axis : axes) {
            float z = axis[1]*sin + axis[2]*cos;
            axis[1] = axis[1]*cos - axis[2]*sin;
            axis[2] = z*cos - axis[0]*hand*sin;
            axis[0] = axis[0]*cos + z*hand*sin;
        }
        for(int i=0;i<3;i++) {
            float[] n=axes[i], u=axes[(i+1)%3], v=axes[(i+2)%3];
            float sign = Math.signum(n[2]);
            if (sign == 0) continue;
            float cx=n[0]*sign, cy=n[1]*sign;
            outline.rewind();
            outline.moveTo(cx-u[0]-v[0],cy-u[1]-v[1]);
            outline.lineTo(cx+u[0]-v[0],cy+u[1]-v[1]);
            outline.lineTo(cx+u[0]+v[0],cy+u[1]+v[1]);
            outline.lineTo(cx-u[0]+v[0],cy-u[1]+v[1]);
            outline.close();
            int light = Math.min(255,(int)(183+77*Math.abs(n[2])-22*cx-31*cy));
            paint.setColor(Color.rgb(light,light-9,light-30));
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(.23f);
            c.drawPath(outline,paint);
            paint.setStyle(Paint.Style.FILL);
            matrix[0]=u[0]*sign; matrix[1]=v[0]; matrix[2]=cx;
            matrix[3]=u[1]*sign; matrix[4]=v[1]; matrix[5]=cy;
            projection.setValues(matrix);
            c.save();
            c.concat(projection);
            int side = i == 2 ? 1 : i+2;
            if (sign < 0) side = 7-side;
            if (number > 6 && side == 1) side = number;
            c.scale(.01f,.01f);
            if (!held || n[2] > .9f) pips(c,side,100);
            c.restore();
        }
    }

    private void axis(int i,float x,float y,float z) {
        axes[i][0]=x; axes[i][1]=y; axes[i][2]=z;
    }

    private void pips(Canvas canvas,int number,float edge) {
        paint.setColor(number==1 ? 0xffae392a : 0xff202627);
        if (held) {
            paint.setTextSize(edge);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("?", -paint.measureText("?") / 2, -(paint.ascent() + paint.descent()) / 2, paint);
            paint.setTypeface(null);
            return;
        }
        if (number <= 6) {
            float offset = edge * .49f;
            float pip = edge * .14f;
            if (number % 2 == 1) canvas.drawCircle(0, 0, pip, paint);
            if (number >= 2) {
                canvas.drawCircle(-offset, -offset, pip, paint);
                canvas.drawCircle(offset, offset, pip, paint);
            }
            if (number >= 4) {
                canvas.drawCircle(offset, -offset, pip, paint);
                canvas.drawCircle(-offset, offset, pip, paint);
            }
            if (number == 6) {
                canvas.drawCircle(-offset, 0, pip, paint);
                canvas.drawCircle(offset, 0, pip, paint);
            }
        } else {
            String numberText = Integer.toString(number);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(edge);
            paint.setTextSize(edge * Math.min(1, edge * 1.45f / paint.measureText(numberText)));
            float baseline = -(paint.ascent() + paint.descent()) / 2;
            canvas.drawText(numberText, -paint.measureText(numberText) / 2, baseline, paint);
            paint.setTypeface(null);
        }
    }
}
