import { Button as ButtonPrimitive } from "@base-ui/react/button"
import { cva, type VariantProps } from "class-variance-authority"
import { cn } from "cn"

// 버튼은 한 종류: 흰 바탕, 검은 1px 선, 명조 17px. 누르거나 마우스를 올리면 검정 바탕에 흰 글씨.
// 덜 중요한 이동은 ghost/link(밑줄 글씨). 다른 variant 이름은 예전 호출부를 위해 남기되 모두 같은 모양이다.
const buttonVariants = cva(
  "inline-flex shrink-0 items-center justify-center gap-2 font-heading text-[17px] leading-tight whitespace-nowrap transition-colors duration-200 select-none disabled:pointer-events-none disabled:opacity-50 motion-reduce:transition-none [&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
  {
    variants: {
      variant: {
        default: "min-h-11 border border-foreground bg-white px-[34px] py-3 text-foreground hover:bg-foreground hover:text-white active:bg-foreground active:text-white",
        outline: "min-h-11 border border-foreground bg-white px-[34px] py-3 text-foreground hover:bg-foreground hover:text-white active:bg-foreground active:text-white",
        secondary: "min-h-11 border border-foreground bg-white px-[34px] py-3 text-foreground hover:bg-foreground hover:text-white active:bg-foreground active:text-white",
        destructive: "min-h-11 border border-destructive bg-white px-[34px] py-3 text-destructive hover:bg-destructive hover:text-white",
        ghost: "min-h-11 px-1 underline decoration-1 underline-offset-[6px] hover:decoration-2",
        link: "min-h-11 px-1 underline decoration-1 underline-offset-[6px] hover:decoration-2",
      },
      size: {
        default: "",
        xs: "",
        sm: "",
        lg: "",
        icon: "size-11 p-0",
        "icon-xs": "size-11 p-0",
        "icon-sm": "size-11 p-0",
        "icon-lg": "size-11 p-0",
      },
    },
    defaultVariants: {
      variant: "default",
      size: "default",
    },
  }
)

function Button({
  className,
  variant = "default",
  size = "default",
  ...props
}: ButtonPrimitive.Props & VariantProps<typeof buttonVariants>) {
  return (
    <ButtonPrimitive
      data-slot="button"
      className={cn(buttonVariants({ variant, size, className }))}
      {...props}
    />
  )
}

export { Button, buttonVariants }
